package id.bni.nara.module.transfers.service;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.AccountMaskingUtil;
import id.bni.nara.common.util.CryptoHashUtil;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.auth.service.PinVerificationService;
import id.bni.nara.module.gamification.service.QuestSyncService;
import id.bni.nara.module.transfers.model.dto.request.SaveRecipientRequest;
import id.bni.nara.module.transfers.model.dto.request.TransferExecuteRequest;
import id.bni.nara.module.transfers.model.dto.request.TransferInquiryRequest;
import id.bni.nara.module.transfers.model.dto.response.BankItemDto;
import id.bni.nara.module.transfers.model.dto.response.InquiryRecipientDto;
import id.bni.nara.module.transfers.model.dto.response.ReceiptRecipientDto;
import id.bni.nara.module.transfers.model.dto.response.ReceiptSourceAccountDto;
import id.bni.nara.module.transfers.model.dto.response.RecipientItemDto;
import id.bni.nara.module.transfers.model.dto.response.RecipientsListDataDto;
import id.bni.nara.module.transfers.model.dto.response.SaveRecipientDataDto;
import id.bni.nara.module.transfers.model.dto.response.TransferInquiryDataDto;
import id.bni.nara.module.transfers.model.dto.response.TransferMethodOptionDto;
import id.bni.nara.module.transfers.model.dto.response.TransferPurposeOptionDto;
import id.bni.nara.module.transfers.model.dto.response.TransferReceiptDataDto;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class TransfersService {

    public static final int MAX_SAVED_RECIPIENTS = 250;
    private static final int DRAFT_TTL_MINUTES = 5;

    private final JdbcTemplate jdbcTemplate;
    private final AccountRepository accountRepository;
    private final PinVerificationService pinVerificationService;
    private final QuestSyncService questSyncService;

    public TransfersService(
            JdbcTemplate jdbcTemplate,
            AccountRepository accountRepository,
            PinVerificationService pinVerificationService,
            QuestSyncService questSyncService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.accountRepository = accountRepository;
        this.pinVerificationService = pinVerificationService;
        this.questSyncService = questSyncService;
    }

    @Transactional(readOnly = true)
    public List<BankItemDto> getBanks() {
        return jdbcTemplate.query(
                """
                SELECT bank_code, bank_name, short_name, supports_bi_fast
                FROM BANKS
                WHERE is_active = 1
                ORDER BY is_home_bank DESC, bank_name ASC
                """,
                (rs, rowNum) -> new BankItemDto(
                        rs.getString("bank_code"),
                        rs.getString("bank_name"),
                        rs.getString("short_name"),
                        rs.getInt("supports_bi_fast") == 1
                )
        );
    }

    @Transactional(readOnly = true)
    public RecipientsListDataDto getRecipients(String userId, String tab, String query) {
        Integer savedCountObj = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM RECIPIENTS WHERE user_id = ? AND is_saved = 1 AND deleted_at IS NULL",
                Integer.class,
                userId
        );
        int savedCount = savedCountObj != null ? savedCountObj : 0;

        String q = query == null ? "" : query.trim().toLowerCase();
        boolean savedOnly = "saved".equalsIgnoreCase(tab);

        StringBuilder sql = new StringBuilder("""
                SELECT r.id, r.alias_name, r.account_holder_name, r.bank_code, b.short_name AS bank_name,
                       r.account_number, r.is_saved, r.is_favorite, r.last_transferred_at
                FROM RECIPIENTS r
                JOIN BANKS b ON b.bank_code = r.bank_code
                WHERE r.user_id = ? AND r.deleted_at IS NULL
                """);
        List<Object> params = new ArrayList<>();
        params.add(userId);

        if (savedOnly) {
            sql.append(" AND r.is_saved = 1 ");
        }
        if (!q.isEmpty()) {
            sql.append("""
                     AND (LOWER(COALESCE(r.alias_name, '')) LIKE ?
                          OR LOWER(r.account_holder_name) LIKE ?
                          OR r.account_number LIKE ?
                          OR LOWER(b.short_name) LIKE ?)
                    """);
            String like = "%" + q + "%";
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(savedOnly
                ? " ORDER BY r.is_favorite DESC, LOWER(COALESCE(r.alias_name, r.account_holder_name)) ASC"
                : " ORDER BY r.last_transferred_at DESC NULLS LAST, r.created_at DESC");

        List<RecipientItemDto> items = jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> {
                    String holder = rs.getString("account_holder_name");
                    String alias = rs.getString("alias_name");
                    OffsetDateTime lastAt = rs.getObject("last_transferred_at", OffsetDateTime.class);
                    return new RecipientItemDto(
                            rs.getString("id"),
                            alias != null ? alias : holder,
                            holder,
                            AccountMaskingUtil.extractInitials(holder),
                            rs.getString("bank_code"),
                            rs.getString("bank_name"),
                            rs.getString("account_number"),
                            rs.getInt("is_saved") == 1,
                            rs.getInt("is_favorite") == 1,
                            WibTimeUtil.toIsoWib(lastAt)
                    );
                },
                params.toArray()
        );

        return new RecipientsListDataDto(MAX_SAVED_RECIPIENTS, savedCount, items);
    }

    @Transactional
    public SaveRecipientDataDto saveRecipient(String userId, SaveRecipientRequest request) {
        String alias = request.aliasName().trim();
        String bankCode = request.bankCode().trim();
        String accNum = request.accountNumber().trim();

        List<Map<String, Object>> banks = jdbcTemplate.queryForList(
                "SELECT short_name FROM BANKS WHERE bank_code = ? AND is_active = 1",
                bankCode
        );
        if (banks.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Bank tujuan tidak valid.");
        }
        String bankShortName = String.valueOf(banks.getFirst().get("SHORT_NAME"));

        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                """
                SELECT id, is_saved FROM RECIPIENTS
                WHERE user_id = ? AND bank_code = ? AND account_number = ? AND deleted_at IS NULL
                """,
                userId, bankCode, accNum
        );
        if (!existing.isEmpty()) {
            String existingId = String.valueOf(existing.getFirst().get("ID"));
            jdbcTemplate.update(
                    "UPDATE RECIPIENTS SET alias_name = ?, is_saved = 1, updated_at = ? WHERE id = ?",
                    alias, Timestamp.from(WibTimeUtil.nowWib().toInstant()), existingId
            );
            return new SaveRecipientDataDto(existingId, alias, bankCode, bankShortName, accNum, true);
        }

        Integer savedCountObj = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM RECIPIENTS WHERE user_id = ? AND is_saved = 1 AND deleted_at IS NULL",
                Integer.class,
                userId
        );
        if (savedCountObj != null && savedCountObj >= MAX_SAVED_RECIPIENTS) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR,
                    "Batas maksimal 250 penerima tersimpan telah tercapai.");
        }

        String id = "rcp_" + CryptoHashUtil.newUuid().substring(0, 8);
        String holderName = resolveDirectoryHolderName(userId, bankCode, accNum, alias.toUpperCase());
        jdbcTemplate.update(
                """
                INSERT INTO RECIPIENTS (id, user_id, bank_code, account_number, account_holder_name, alias_name, is_saved, is_favorite)
                VALUES (?, ?, ?, ?, ?, ?, 1, 0)
                """,
                id, userId, bankCode, accNum, holderName, alias
        );

        return new SaveRecipientDataDto(id, alias, bankCode, bankShortName, accNum, true);
    }

    @Transactional
    public void deleteRecipient(String userId, String recipientId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, user_id FROM RECIPIENTS WHERE id = ? AND deleted_at IS NULL",
                recipientId
        );
        if (rows.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Penerima tidak ditemukan.");
        }
        String ownerId = String.valueOf(rows.getFirst().get("USER_ID"));
        if (!ownerId.equals(userId)) {
            throw new BusinessException(ErrorCodeEnum.FORBIDDEN, "Kamu tidak berhak menghapus penerima ini.");
        }
        jdbcTemplate.update(
                "UPDATE RECIPIENTS SET deleted_at = ?, updated_at = ? WHERE id = ?",
                Timestamp.from(WibTimeUtil.nowWib().toInstant()),
                Timestamp.from(WibTimeUtil.nowWib().toInstant()),
                recipientId
        );
    }

    @Transactional
    public TransferInquiryDataDto inquiryTransfer(String userId, TransferInquiryRequest request) {
        String type = request.type().trim().toUpperCase();
        String bankCode;
        String accountNumber;
        String holderName;
        String recipientId = null;

        if ("PROXY".equals(type)) {
            if (request.proxyValue() == null || request.proxyValue().isBlank()) {
                throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Nomor HP atau email proxy BI-Fast wajib diisi.");
            }
            String proxy = request.proxyValue().trim();
            List<Map<String, Object>> userMatches = jdbcTemplate.queryForList(
                    """
                    SELECT u.full_name, a.account_number, b.bank_code
                    FROM USERS u
                    JOIN ACCOUNTS a ON a.user_id = u.id AND a.status = 'ACTIVE'
                    JOIN BANKS b ON b.is_home_bank = 1 AND b.is_active = 1
                    WHERE LOWER(u.email) = LOWER(?) AND u.status = 'ACTIVE'
                    ORDER BY a.is_primary DESC, a.created_at ASC
                    FETCH FIRST 1 ROWS ONLY
                    """,
                    proxy
            );
            if (!userMatches.isEmpty()) {
                Map<String, Object> m = userMatches.getFirst();
                bankCode = String.valueOf(m.get("BANK_CODE"));
                accountNumber = String.valueOf(m.get("ACCOUNT_NUMBER"));
                holderName = String.valueOf(m.get("FULL_NAME")).toUpperCase();
            } else {
                List<Map<String, Object>> rcpMatches = jdbcTemplate.queryForList(
                        """
                        SELECT r.id, r.bank_code, r.account_number, r.account_holder_name
                        FROM RECIPIENTS r
                        WHERE r.user_id = ? AND r.deleted_at IS NULL
                          AND (r.account_number = ? OR LOWER(COALESCE(r.alias_name, '')) = LOWER(?))
                        ORDER BY r.is_saved DESC, r.last_transferred_at DESC NULLS LAST
                        FETCH FIRST 1 ROWS ONLY
                        """,
                        userId, proxy, proxy
                );
                if (rcpMatches.isEmpty()) {
                    throw new BusinessException(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Proxy BI-Fast tidak ditemukan atau belum terdaftar.");
                }
                Map<String, Object> m = rcpMatches.getFirst();
                recipientId = String.valueOf(m.get("ID"));
                bankCode = String.valueOf(m.get("BANK_CODE"));
                accountNumber = String.valueOf(m.get("ACCOUNT_NUMBER"));
                holderName = String.valueOf(m.get("ACCOUNT_HOLDER_NAME"));
            }
        } else {
            if (request.bankCode() == null || request.bankCode().isBlank()
                    || request.accountNumber() == null || request.accountNumber().isBlank()) {
                throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Bank tujuan dan nomor rekening wajib diisi.");
            }
            bankCode = request.bankCode().trim();
            accountNumber = request.accountNumber().trim();
            if ("0000000000".equals(accountNumber)) {
                throw new BusinessException(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Nomor rekening tujuan tidak ditemukan.");
            }
            List<Map<String, Object>> rcpRows = jdbcTemplate.queryForList(
                    """
                    SELECT id, account_holder_name FROM RECIPIENTS
                    WHERE user_id = ? AND bank_code = ? AND account_number = ? AND deleted_at IS NULL
                    """,
                    userId, bankCode, accountNumber
            );
            if (!rcpRows.isEmpty()) {
                recipientId = String.valueOf(rcpRows.getFirst().get("ID"));
                holderName = String.valueOf(rcpRows.getFirst().get("ACCOUNT_HOLDER_NAME"));
            } else {
                holderName = resolveDirectoryHolderName(userId, bankCode, accountNumber, null);
            }
        }

        return createTransferDraft(userId, null, recipientId, null, bankCode, accountNumber, holderName, request.transferMethod(), null);
    }

    @Transactional
    public TransferInquiryDataDto createTransferDraft(
            String userId,
            String intentId,
            String recipientId,
            String sourceAccountId,
            String bankCode,
            String accountNumber,
            String holderName,
            String preferredMethod,
            Long amount
    ) {
        List<Map<String, Object>> bankRows = jdbcTemplate.queryForList(
                "SELECT short_name, is_home_bank, supports_bi_fast, supports_online FROM BANKS WHERE bank_code = ? AND is_active = 1",
                bankCode
        );
        if (bankRows.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Bank tujuan tidak ditemukan.");
        }
        Map<String, Object> bank = bankRows.getFirst();
        String bankShortName = String.valueOf(bank.get("SHORT_NAME"));
        boolean isHomeBank = ((Number) bank.get("IS_HOME_BANK")).intValue() == 1;

        List<TransferMethodOptionDto> availableMethods = buildAvailableMethods(isHomeBank);
        String resolvedMethod = (preferredMethod != null && !preferredMethod.isBlank())
                ? preferredMethod.trim().toUpperCase()
                : (isHomeBank ? "INTERNAL" : "BI_FAST");
        if (!isHomeBank && "INTERNAL".equals(resolvedMethod)) {
            resolvedMethod = "BI_FAST";
        }
        long feeAmount = resolveMethodFee(resolvedMethod);

        String inquiryToken = "inq_tok_" + CryptoHashUtil.randomTokenHex(12);
        String draftId = "drf_" + CryptoHashUtil.newUuid().substring(0, 12);
        OffsetDateTime now = WibTimeUtil.nowWib();
        OffsetDateTime expiresAt = now.plusMinutes(DRAFT_TTL_MINUTES);

        jdbcTemplate.update(
                """
                INSERT INTO TRANSFER_DRAFTS (
                    id, token_hash, user_id, intent_id, recipient_id, source_account_id,
                    dest_bank_code, method_code, dest_account_number, dest_account_holder_name,
                    switch_inquiry_ref, amount, fee_amount, expires_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                draftId,
                CryptoHashUtil.sha256Hex(inquiryToken),
                userId,
                intentId,
                recipientId,
                sourceAccountId,
                bankCode,
                resolvedMethod,
                accountNumber,
                holderName,
                "INQ-" + WibTimeUtil.refPrefixNow(),
                amount,
                feeAmount,
                Timestamp.from(expiresAt.toInstant())
        );

        return new TransferInquiryDataDto(
                inquiryToken,
                WibTimeUtil.toIsoWib(expiresAt),
                new InquiryRecipientDto(
                        holderName,
                        bankCode,
                        bankShortName,
                        accountNumber,
                        AccountMaskingUtil.extractInitials(holderName)
                ),
                availableMethods,
                List.of(
                        new TransferPurposeOptionDto("OTHERS", "Lainnya"),
                        new TransferPurposeOptionDto("TRANSFER_OF_WEALTH", "Pemindahan Dana"),
                        new TransferPurposeOptionDto("PURCHASE", "Pembelian Barang/Jasa")
                )
        );
    }

    @Transactional
    public TransferReceiptDataDto executeTransfer(
            String userId,
            String idempotencyKey,
            TransferExecuteRequest request,
            String sessionId,
            String ipAddress
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Header Idempotency-Key wajib disertakan.");
        }
        String idemKey = idempotencyKey.trim();

        // 1. Idempotency check before PIN/debit
        List<Map<String, Object>> existingTx = jdbcTemplate.queryForList(
                """
                SELECT t.id, t.ref_id, t.amount, t.fee_amount, t.total_amount, t.created_at,
                       td.dest_account_holder_name, td.dest_account_number, b.short_name AS bank_name,
                       a.product_name, a.account_number AS src_acc_num, a.effective_balance
                FROM TRANSFERS t
                JOIN TRANSFER_DRAFTS td ON td.id = t.draft_id
                JOIN BANKS b ON b.bank_code = td.dest_bank_code
                JOIN ACCOUNTS a ON a.id = t.source_account_id
                WHERE t.user_id = ? AND t.idempotency_key = ?
                """,
                userId, idemKey
        );
        if (!existingTx.isEmpty()) {
            Map<String, Object> prev = existingTx.getFirst();
            long prevAmt = ((Number) prev.get("AMOUNT")).longValue();
            if (prevAmt != request.amount()) {
                throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION,
                        "Idempotency-Key sudah digunakan untuk nominal transaksi berbeda.",
                        Map.of("refId", String.valueOf(prev.get("REF_ID"))));
            }
            OffsetDateTime ts = toWibOffset(prev.get("CREATED_AT"));
            return new TransferReceiptDataDto(
                    String.valueOf(prev.get("REF_ID")),
                    "SUCCESS",
                    WibTimeUtil.toIsoWib(ts),
                    WibTimeUtil.formatReceiptTimestamp(ts),
                    prevAmt,
                    ((Number) prev.get("FEE_AMOUNT")).longValue(),
                    ((Number) prev.get("TOTAL_AMOUNT")).longValue(),
                    new ReceiptRecipientDto(
                            String.valueOf(prev.get("DEST_ACCOUNT_HOLDER_NAME")),
                            String.valueOf(prev.get("BANK_NAME")),
                            String.valueOf(prev.get("DEST_ACCOUNT_NUMBER")),
                            true
                    ),
                    new ReceiptSourceAccountDto(
                            String.valueOf(prev.get("PRODUCT_NAME")),
                            AccountMaskingUtil.maskAccountNumber(String.valueOf(prev.get("SRC_ACC_NUM"))),
                            ((Number) prev.get("EFFECTIVE_BALANCE")).longValue()
                    )
            );
        }

        // 2. Validate draft via v_transfer_draft_state
        String tokenHash = CryptoHashUtil.sha256Hex(request.inquiryToken().trim());
        List<Map<String, Object>> draftRows = jdbcTemplate.queryForList(
                """
                SELECT d.id, d.user_id, d.recipient_id, d.dest_bank_code, d.dest_account_number,
                       d.dest_account_holder_name, d.amount, d.draft_state, b.short_name AS bank_name, b.is_home_bank
                FROM v_transfer_draft_state d
                JOIN BANKS b ON b.bank_code = d.dest_bank_code
                WHERE d.token_hash = ?
                """,
                tokenHash
        );
        if (draftRows.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Token inquiry transfer tidak ditemukan.");
        }
        Map<String, Object> draft = draftRows.getFirst();
        if (!userId.equals(String.valueOf(draft.get("USER_ID")))) {
            throw new BusinessException(ErrorCodeEnum.FORBIDDEN, "Token inquiry bukan milik pengguna ini.");
        }

        String draftState = String.valueOf(draft.get("DRAFT_STATE"));
        if ("USED".equals(draftState)) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Draf transfer ini sudah pernah dieksekusi.");
        }
        if (!"ACTIVE".equals(draftState)) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Sesi konfirmasi transfer sudah kedaluwarsa. Ulangi inquiry.");
        }
        if (draft.get("AMOUNT") instanceof Number draftAmount && draftAmount.longValue() != request.amount()) {
            throw new BusinessException(
                    ErrorCodeEnum.VALIDATION_ERROR,
                    "Nominal transfer tidak sesuai dengan draf inquiry.",
                    Map.of("expectedAmount", draftAmount.longValue(), "requestedAmount", request.amount())
            );
        }

        String draftId = String.valueOf(draft.get("ID"));

        // 3. HITL PIN verification in REQUIRES_NEW (persists lockout even on rollback)
        OffsetDateTime pinVerifiedAt = pinVerificationService.verifyPinOrThrow(
                userId, request.pin(), sessionId, draftId, ipAddress, false
        );

        // 4. Row-level lock on source account (SELECT ... FOR UPDATE)
        Account sourceAccount = accountRepository.findByIdAndUserIdForUpdate(request.sourceAccountId().trim(), userId)
                .orElseThrow(() -> {
                    boolean existsOther = accountRepository.findById(request.sourceAccountId().trim()).isPresent();
                    if (existsOther) {
                        return new BusinessException(ErrorCodeEnum.FORBIDDEN, "Rekening sumber bukan milik pengguna ini.");
                    }
                    return new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Rekening sumber tidak ditemukan.");
                });

        // 5. Server-side method & fee calculation + balance check
        String methodCode = request.transferMethod().trim().toUpperCase();
        boolean isHomeBank = ((Number) draft.get("IS_HOME_BANK")).intValue() == 1;
        if ("INTERNAL".equals(methodCode) && !isHomeBank) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Metode INTERNAL hanya berlaku untuk transfer sesama BNI.");
        }
        long adminFee = resolveMethodFee(methodCode);
        long totalAmount = Math.addExact(request.amount(), adminFee);
        long currentBal = sourceAccount.getEffectiveBalance().longValue();

        if (currentBal < totalAmount) {
            throw new BusinessException(
                    ErrorCodeEnum.INSUFFICIENT_BALANCE,
                    "Saldo rekening tidak mencukupi untuk transfer + biaya admin.",
                    Map.of("requiredAmount", totalAmount, "availableBalance", currentBal)
            );
        }

        // 6. Atomic balance deduction & append-only inserts
        OffsetDateTime now = WibTimeUtil.nowWib();
        BigDecimal newBalance = sourceAccount.getEffectiveBalance().subtract(BigDecimal.valueOf(totalAmount));
        sourceAccount.setEffectiveBalance(newBalance);
        sourceAccount.setUpdatedAt(now);
        accountRepository.save(sourceAccount);

        String transferId = "txf_" + CryptoHashUtil.newUuid().substring(0, 12);
        String refId = WibTimeUtil.refPrefixNow() + String.format("%06d", Math.abs(transferId.hashCode()) % 1_000_000);
        String purposeCode = (request.purposeCode() != null && !request.purposeCode().isBlank())
                ? request.purposeCode().trim().toUpperCase()
                : "OTHERS";
        String note = request.note() != null ? request.note().trim() : "";

        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO TRANSFERS (
                        id, ref_id, user_id, draft_id, source_account_id, method_code,
                        amount, fee_amount, currency, purpose_code, category_code, note,
                        status, switch_ref, idempotency_key, pin_verified_at, created_at, updated_at
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'IDR', ?, 'OUTGOING_TRANSFER', ?, 'SUCCESS', ?, ?, ?, ?, ?)
                    """,
                    transferId,
                    refId,
                    userId,
                    draftId,
                    sourceAccount.getId(),
                    methodCode,
                    request.amount(),
                    adminFee,
                    purposeCode,
                    note.isEmpty() ? null : note,
                    "SW-" + refId,
                    idemKey,
                    Timestamp.from(pinVerifiedAt.toInstant()),
                    Timestamp.from(now.toInstant()),
                    Timestamp.from(now.toInstant())
            );
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Transaksi duplikat terdeteksi.");
        }

        jdbcTemplate.update(
                """
                INSERT INTO TRANSFER_STATUS_HISTORY (transfer_id, from_status, to_status, detail, changed_by, created_at)
                VALUES (?, NULL, 'PROCESSING', 'Validasi PIN dan saldo dimulai', 'TRANSFER_ENGINE', ?)
                """,
                transferId, Timestamp.from(now.toInstant())
        );
        jdbcTemplate.update(
                """
                INSERT INTO TRANSFER_STATUS_HISTORY (transfer_id, from_status, to_status, detail, changed_by, created_at)
                VALUES (?, 'PROCESSING', 'SUCCESS', 'Dana berhasil didebit dan diteruskan', 'TRANSFER_ENGINE', ?)
                """,
                transferId, Timestamp.from(now.toInstant())
        );

        String destBankName = String.valueOf(draft.get("BANK_NAME"));
        String destHolder = String.valueOf(draft.get("DEST_ACCOUNT_HOLDER_NAME"));
        String destAccNum = String.valueOf(draft.get("DEST_ACCOUNT_NUMBER"));
        String merchantLabel = destBankName + " · " + destHolder;

        jdbcTemplate.update(
                """
                INSERT INTO ACCOUNT_LEDGER_ENTRIES (
                    account_id, transfer_id, entry_type, entry_code, category_code,
                    merchant_name, description, amount, balance_after, status, created_at
                )
                VALUES (?, ?, 'DEBIT', 'TRANSFER', 'OUTGOING_TRANSFER', ?, 'Transfer', ?, ?, 'SUCCESS', ?)
                """,
                sourceAccount.getId(),
                transferId,
                merchantLabel,
                request.amount(),
                newBalance.add(BigDecimal.valueOf(adminFee)),
                Timestamp.from(now.toInstant())
        );

        if (adminFee > 0) {
            jdbcTemplate.update(
                    """
                    INSERT INTO ACCOUNT_LEDGER_ENTRIES (
                        account_id, transfer_id, entry_type, entry_code, category_code,
                        merchant_name, description, amount, balance_after, status, created_at
                    )
                    VALUES (?, ?, 'DEBIT', 'FEE', 'FEE', ?, 'Biaya Admin', ?, ?, 'SUCCESS', ?)
                    """,
                    sourceAccount.getId(),
                    transferId,
                    methodCode + " TRANSFER FEE",
                    adminFee,
                    newBalance,
                    Timestamp.from(now.toInstant())
            );
        }

        boolean isSaved = false;
        String destBankCode = String.valueOf(draft.get("DEST_BANK_CODE"));
        if (draft.get("RECIPIENT_ID") != null) {
            String rcpId = String.valueOf(draft.get("RECIPIENT_ID"));
            jdbcTemplate.update(
                    "UPDATE RECIPIENTS SET last_transferred_at = ?, updated_at = ? WHERE id = ?",
                    Timestamp.from(now.toInstant()), Timestamp.from(now.toInstant()), rcpId
            );
            Integer savedFlag = jdbcTemplate.queryForObject(
                    "SELECT is_saved FROM RECIPIENTS WHERE id = ?", Integer.class, rcpId);
            isSaved = savedFlag != null && savedFlag == 1;
        } else {
            List<Map<String, Object>> existingRcp = jdbcTemplate.queryForList(
                    """
                    SELECT id, is_saved FROM RECIPIENTS
                    WHERE user_id = ? AND bank_code = ? AND account_number = ? AND deleted_at IS NULL
                    """,
                    userId, destBankCode, destAccNum
            );
            if (!existingRcp.isEmpty()) {
                Map<String, Object> rec = existingRcp.getFirst();
                jdbcTemplate.update(
                        "UPDATE RECIPIENTS SET last_transferred_at = ?, updated_at = ? WHERE id = ?",
                        Timestamp.from(now.toInstant()), Timestamp.from(now.toInstant()), String.valueOf(rec.get("ID"))
                );
                isSaved = ((Number) rec.get("IS_SAVED")).intValue() == 1;
            } else {
                String newRcpId = "rcp_" + CryptoHashUtil.newUuid().substring(0, 12);
                String alias = destHolder.length() > 25 ? destHolder.substring(0, 25) : destHolder;
                Timestamp nowTs = Timestamp.from(now.toInstant());
                jdbcTemplate.update(
                        """
                        INSERT INTO RECIPIENTS (
                            id, user_id, bank_code, account_number, account_holder_name,
                            alias_name, is_saved, is_favorite, name_verified_at,
                            last_transferred_at, created_at, updated_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, 0, 0, ?, ?, ?, ?)
                        """,
                        newRcpId, userId, destBankCode, destAccNum, destHolder,
                        alias, nowTs, nowTs, nowTs, nowTs
                );
            }
        }

        // 7. Sync Dual-Track Quest progress (0 XP from raw nominal!)
        questSyncService.syncQuestProgress(userId, "OUTGOING_TRANSFER", request.amount());

        return new TransferReceiptDataDto(
                refId,
                "SUCCESS",
                WibTimeUtil.toIsoWib(now),
                WibTimeUtil.formatReceiptTimestamp(now),
                request.amount(),
                adminFee,
                totalAmount,
                new ReceiptRecipientDto(destHolder, destBankName, destAccNum, isSaved),
                new ReceiptSourceAccountDto(
                        sourceAccount.getProductName(),
                        AccountMaskingUtil.maskAccountNumber(sourceAccount.getAccountNumber()),
                        newBalance.longValue()
                )
        );
    }

    public List<TransferMethodOptionDto> buildAvailableMethods(boolean isHomeBank) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT method_code, method_name, fee_amount FROM TRANSFER_METHODS WHERE is_active = 1 ORDER BY fee_amount ASC"
        );
        List<TransferMethodOptionDto> result = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            String code = String.valueOf(r.get("METHOD_CODE"));
            if ("INTERNAL".equals(code) && !isHomeBank) {
                continue;
            }
            result.add(new TransferMethodOptionDto(
                    code,
                    String.valueOf(r.get("METHOD_NAME")),
                    ((Number) r.get("FEE_AMOUNT")).longValue()
            ));
        }
        return result;
    }

    public long resolveMethodFee(String methodCode) {
        List<BigDecimal> fees = jdbcTemplate.queryForList(
                "SELECT fee_amount FROM TRANSFER_METHODS WHERE method_code = ? AND is_active = 1",
                BigDecimal.class,
                methodCode
        );
        if (fees.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Metode transfer tidak didukung: " + methodCode);
        }
        return fees.getFirst().longValue();
    }

    @Transactional(readOnly = true)
    public boolean isHomeBank(String bankCode) {
        if (bankCode == null || bankCode.isBlank()) {
            return false;
        }
        List<Integer> homeFlags = jdbcTemplate.queryForList(
                "SELECT is_home_bank FROM BANKS WHERE bank_code = ? AND is_active = 1",
                Integer.class,
                bankCode.trim()
        );
        return !homeFlags.isEmpty() && homeFlags.getFirst() == 1;
    }

    private String resolveDirectoryHolderName(String userId, String bankCode, String accNum, String customFallback) {
        List<String> existing = jdbcTemplate.queryForList(
                """
                SELECT account_holder_name FROM RECIPIENTS
                WHERE user_id = ? AND bank_code = ? AND account_number = ? AND deleted_at IS NULL
                """,
                String.class, userId, bankCode, accNum
        );
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }
        List<String> internalHolder = jdbcTemplate.queryForList(
                """
                SELECT u.full_name
                FROM ACCOUNTS a
                JOIN USERS u ON u.id = a.user_id
                JOIN BANKS b ON b.bank_code = ? AND b.is_home_bank = 1 AND b.is_active = 1
                WHERE a.account_number = ? AND a.status = 'ACTIVE'
                """,
                String.class, bankCode, accNum
        );
        if (!internalHolder.isEmpty()) {
            return internalHolder.getFirst().toUpperCase();
        }
        if (customFallback != null && !customFallback.isBlank()) {
            return customFallback;
        }
        List<String> bankShort = jdbcTemplate.queryForList(
                "SELECT short_name FROM BANKS WHERE bank_code = ? AND is_active = 1",
                String.class, bankCode
        );
        String bankLabel = bankShort.isEmpty() ? "BANK" : bankShort.getFirst().toUpperCase();
        return "NASABAH " + bankLabel + " " + AccountMaskingUtil.last4Digits(accNum);
    }

    private OffsetDateTime toWibOffset(Object val) {
        if (val instanceof OffsetDateTime odt) return odt.atZoneSameInstant(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
        if (val instanceof Timestamp ts) return WibTimeUtil.toWib(ts.toInstant());
        return WibTimeUtil.nowWib();
    }
}
