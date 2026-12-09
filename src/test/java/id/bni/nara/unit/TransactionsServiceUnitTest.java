package id.bni.nara.unit;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.transactions.mapper.TransactionMapper;
import id.bni.nara.module.transactions.model.constants.FundingSourceGroupEnum;
import id.bni.nara.module.transactions.model.constants.LedgerEntryStatusEnum;
import id.bni.nara.module.transactions.model.constants.TransactionDefaultEnum;
import id.bni.nara.module.transactions.model.constants.TransactionDirectionEnum;
import id.bni.nara.module.transactions.model.constants.TransactionErrorDetailKeyEnum;
import id.bni.nara.module.transactions.model.dto.internal.TransactionHistoryPageResult;
import id.bni.nara.module.transactions.repository.AccountLedgerEntryRepository;
import id.bni.nara.module.transactions.repository.projection.TransactionHistoryProjection;
import id.bni.nara.module.transactions.service.TransactionsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionsServiceUnitTest {

    @Mock
    private AccountLedgerEntryRepository accountLedgerEntryRepository;

    @Mock
    private AccountRepository accountRepository;

    private TransactionsService transactionsService;

    @BeforeEach
    void setUp() {
        transactionsService = new TransactionsService(
                accountLedgerEntryRepository,
                accountRepository,
                new TransactionMapper()
        );
    }

    @Test
    void getTransactionHistory_sourceIdsAll_disablesSourceFilterUsesDefaultPaginationAndReturnsSources() {
        Account account = new Account();
        account.setId("acc_01");
        account.setUserId("usr_01");
        account.setAccountNumber("1000000001");
        account.setProductName("TAPLUS BNI");

        when(accountLedgerEntryRepository.findTransactionHistory(
                eq("usr_01"), anyBoolean(), anyList(), anyBoolean(), anyList(),
                anyBoolean(), anyList(), anyBoolean(), any(), anyBoolean(), any(), any(Pageable.class)
        )).thenReturn(Page.empty(PageRequest.of(0, 50)));
        when(accountRepository.findByUserIdOrderByIsPrimaryDescAccountNumberAsc("usr_01"))
                .thenReturn(List.of(account));

        TransactionHistoryPageResult result = transactionsService.getTransactionHistory(
                "usr_01", null, "ALL", null, null, null, null, null, null, null
        );

        String sentinel = TransactionDefaultEnum.EMPTY_FILTER_SENTINEL.getValue();
        verify(accountLedgerEntryRepository).findTransactionHistory(
                eq("usr_01"),
                eq(false),
                eq(List.of(sentinel)),
                eq(false),
                eq(List.of(sentinel)),
                eq(false),
                eq(List.of(sentinel)),
                eq(false),
                any(),
                eq(false),
                any(),
                eq(PageRequest.of(0, 50))
        );

        assertThat(result.data().items()).isEmpty();
        assertThat(result.data().availableSources()).hasSize(1);
        assertThat(result.data().availableSources().getFirst().group()).isEqualTo(FundingSourceGroupEnum.SAVINGS.name());
        assertThat(result.data().availableSources().getFirst().displayNumber()).isEqualTo("1000000001");
        assertThat(result.pagination().page()).isZero();
        assertThat(result.pagination().size()).isEqualTo(50);
        assertThat(result.pagination().totalElements()).isZero();
    }

    @Test
    void getTransactionHistory_monthFilter_resolvesExactWibMonthBoundaries() {
        when(accountLedgerEntryRepository.findTransactionHistory(
                eq("usr_01"), anyBoolean(), anyList(), anyBoolean(), anyList(),
                anyBoolean(), anyList(), anyBoolean(), any(), anyBoolean(), any(), any(Pageable.class)
        )).thenReturn(Page.empty(PageRequest.of(0, 50)));
        when(accountRepository.findByUserIdOrderByIsPrimaryDescAccountNumberAsc("usr_01"))
                .thenReturn(List.of());

        transactionsService.getTransactionHistory(
                "usr_01", "2026-11", null, null, null, null, null, null, null, null
        );

        ArgumentCaptor<OffsetDateTime> startCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
        ArgumentCaptor<OffsetDateTime> endCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(accountLedgerEntryRepository).findTransactionHistory(
                eq("usr_01"),
                eq(false),
                anyList(),
                eq(false),
                anyList(),
                eq(false),
                anyList(),
                eq(true),
                startCaptor.capture(),
                eq(true),
                endCaptor.capture(),
                any(Pageable.class)
        );

        assertThat(startCaptor.getValue())
                .isEqualTo(LocalDate.of(2026, 11, 1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime());
        assertThat(endCaptor.getValue())
                .isEqualTo(LocalDate.of(2026, 12, 1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime());
    }

    @Test
    void getTransactionHistory_rejectsMalformedMonth() {
        assertThatThrownBy(() -> transactionsService.getTransactionHistory(
                "usr_01", "2026-99", null, null, null, null, null, null, null, null
        )).isInstanceOf(DateTimeParseException.class);
        verifyNoInteractions(accountLedgerEntryRepository);
    }

    @Test
    void getTransactionHistory_rejectsUnsupportedPeriodPreset() {
        assertThatThrownBy(() -> transactionsService.getTransactionHistory(
                "usr_01", null, null, "LAST_YEAR", null, null, null, null, null, null
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCodeEnum.VALIDATION_ERROR);
                    assertThat(be.getDetails())
                            .containsEntry(TransactionErrorDetailKeyEnum.PERIOD_PRESET.getKey(), "LAST_YEAR");
                });
        verifyNoInteractions(accountLedgerEntryRepository);
    }

    @Test
    void getTransactionHistory_rejectsCustomDateRangeWhenStartAfterEnd() {
        assertThatThrownBy(() -> transactionsService.getTransactionHistory(
                "usr_01", null, null, "CUSTOM", "2026-12-10", "2026-12-01", null, null, null, null
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCodeEnum.VALIDATION_ERROR);
                    assertThat(be.getDetails())
                            .containsEntry(TransactionErrorDetailKeyEnum.START_DATE.getKey(), "2026-12-10")
                            .containsEntry(TransactionErrorDetailKeyEnum.END_DATE.getKey(), "2026-12-01");
                });
        verifyNoInteractions(accountLedgerEntryRepository);
    }

    @Test
    void getTransactionHistory_rejectsUnsupportedStatusFilter() {
        assertThatThrownBy(() -> transactionsService.getTransactionHistory(
                "usr_01", null, null, null, null, null, null, "SUCCESS,UNKNOWN", null, null
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCodeEnum.VALIDATION_ERROR);
                    assertThat(be.getDetails())
                            .containsEntry(TransactionErrorDetailKeyEnum.STATUS.getKey(), "UNKNOWN");
                });
        verifyNoInteractions(accountLedgerEntryRepository);
    }

    @Test
    void getTransactionHistory_rejectsInvalidPaginationBounds() {
        assertThatThrownBy(() -> transactionsService.getTransactionHistory(
                "usr_01", null, null, null, null, null, null, null, -1, 20
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCodeEnum.VALIDATION_ERROR);
                    assertThat(be.getDetails())
                            .containsEntry(TransactionErrorDetailKeyEnum.PAGE.getKey(), -1);
                });

        assertThatThrownBy(() -> transactionsService.getTransactionHistory(
                "usr_01", null, null, null, null, null, null, null, 0, 201
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCodeEnum.VALIDATION_ERROR);
                    assertThat(be.getDetails())
                            .containsEntry(TransactionErrorDetailKeyEnum.SIZE.getKey(), 201);
                });

        verifyNoInteractions(accountLedgerEntryRepository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getTransactionHistory_pushesMethodsAndPaginationToDbAndMapsBigDecimalAmounts() {
        OffsetDateTime wibEpochSample = LocalDate.of(2026, 12, 1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
        TransactionHistoryProjection transferRow = mockProjection(
                101L, "acc_01", "DEBIT", "BCA - SITI", "Transfer ke Siti",
                new BigDecimal("75000.00"), "SUCCESS", "BI_FAST",
                wibEpochSample.plusHours(10)
        );
        TransactionHistoryProjection qrisRow = mockProjection(
                102L, "acc_01", "CREDIT", "QRIS Refund", "Refund QRIS",
                new BigDecimal("25500.50"), "PENDING", "QRIS",
                wibEpochSample.plusHours(9)
        );

        Pageable requestedPage = PageRequest.of(1, 2);
        Page<TransactionHistoryProjection> dbPage = new PageImpl<>(List.of(transferRow, qrisRow), requestedPage, 6L);

        when(accountLedgerEntryRepository.findTransactionHistory(
                eq("usr_01"), anyBoolean(), anyList(), anyBoolean(), anyList(),
                anyBoolean(), anyList(), anyBoolean(), any(), anyBoolean(), any(), eq(requestedPage)
        )).thenReturn(dbPage);
        when(accountRepository.findByUserIdOrderByIsPrimaryDescAccountNumberAsc("usr_01"))
                .thenReturn(List.of());

        TransactionHistoryPageResult result = transactionsService.getTransactionHistory(
                "usr_01", null, "acc_01", "LAST_7_DAYS", null, null, "transfer, qris", "success, pending", 1, 2
        );

        ArgumentCaptor<List<String>> methodCodesCaptor = ArgumentCaptor.forClass(List.class);
        verify(accountLedgerEntryRepository).findTransactionHistory(
                eq("usr_01"),
                eq(true),
                eq(List.of("acc_01")),
                eq(true),
                eq(List.of(LedgerEntryStatusEnum.SUCCESS.name(), LedgerEntryStatusEnum.PENDING.name())),
                eq(true),
                methodCodesCaptor.capture(),
                eq(true),
                any(),
                eq(false),
                any(),
                eq(requestedPage)
        );

        assertThat(methodCodesCaptor.getValue())
                .containsExactlyInAnyOrder("INTERNAL", "BI_FAST", "REALTIME_ONLINE", "TRANSFER", "QRIS");

        assertThat(result.data().items()).hasSize(2);
        assertThat(result.data().items().get(0).id()).isEqualTo("tx_101");
        assertThat(result.data().items().get(0).methodLabel()).isEqualTo("Transfer");
        assertThat(result.data().items().get(0).statusLabel()).isEqualTo("Berhasil");
        assertThat(result.data().items().get(0).type()).isEqualTo(TransactionDirectionEnum.EXPENSE.name());
        assertThat(result.data().items().get(0).amount()).isEqualByComparingTo("75000");
        assertThat(result.data().items().get(0).amount().scale()).isZero();

        assertThat(result.data().items().get(1).id()).isEqualTo("tx_102");
        assertThat(result.data().items().get(1).methodLabel()).isEqualTo("QRIS");
        assertThat(result.data().items().get(1).statusLabel()).isEqualTo("Diproses");
        assertThat(result.data().items().get(1).type()).isEqualTo(TransactionDirectionEnum.INCOME.name());
        assertThat(result.data().items().get(1).amount()).isEqualByComparingTo("25500.5");

        assertThat(result.pagination().page()).isEqualTo(1);
        assertThat(result.pagination().size()).isEqualTo(2);
        assertThat(result.pagination().totalElements()).isEqualTo(6L);
        assertThat(result.pagination().totalPages()).isEqualTo(3);
        assertThat(result.pagination().hasNext()).isTrue();
        assertThat(result.pagination().hasPrevious()).isTrue();
    }

    private TransactionHistoryProjection mockProjection(
            Long id,
            String accountId,
            String entryType,
            String merchantName,
            String description,
            BigDecimal amount,
            String status,
            String methodCode,
            OffsetDateTime createdAt
    ) {
        TransactionHistoryProjection projection = mock(TransactionHistoryProjection.class);
        when(projection.getLedgerEntryId()).thenReturn(id);
        when(projection.getAccountId()).thenReturn(accountId);
        when(projection.getEntryType()).thenReturn(entryType);
        when(projection.getMerchantName()).thenReturn(merchantName);
        when(projection.getDescription()).thenReturn(description);
        when(projection.getAmount()).thenReturn(amount);
        when(projection.getStatus()).thenReturn(status);
        when(projection.getMethodCode()).thenReturn(methodCode);
        when(projection.getCreatedAt()).thenReturn(createdAt);
        return projection;
    }
}
