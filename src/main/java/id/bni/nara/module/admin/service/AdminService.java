package id.bni.nara.module.admin.service;

import id.bni.nara.common.api.Pagination;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.dto.request.UpdateUserStatusRequest;
import id.bni.nara.module.admin.model.dto.response.ActiveInactiveCountDto;
import id.bni.nara.module.admin.model.dto.response.AdminOverviewDto;
import id.bni.nara.module.admin.model.dto.response.AiRoutingMetricsDto;
import id.bni.nara.module.admin.model.dto.response.CategoryAmountDto;
import id.bni.nara.module.admin.model.dto.response.CategoryVolumeDto;
import id.bni.nara.module.admin.model.dto.response.LockedAccountsDto;
import id.bni.nara.module.admin.model.dto.response.MasterDataCountDto;
import id.bni.nara.module.admin.model.dto.response.QuestOverviewDto;
import id.bni.nara.module.admin.model.dto.response.SecurityEventItemDto;
import id.bni.nara.module.admin.model.dto.response.TierBreakdownDto;
import id.bni.nara.module.admin.model.dto.response.UserStatusUpdateResultDto;
import id.bni.nara.module.accounts.repository.EwalletProviderRepository;
import id.bni.nara.module.admin.support.AdminSupport;
import id.bni.nara.module.auth.model.constants.UserStatusEnum;
import id.bni.nara.module.auth.model.entity.AppUser;
import id.bni.nara.module.auth.repository.AppUserRepository;
import id.bni.nara.module.auth.repository.AuthSessionRepository;
import id.bni.nara.module.auth.repository.UserCredentialRepository;
import id.bni.nara.module.auth.service.SecurityEventService;
import id.bni.nara.module.gamification.repository.BadgeDefinitionRepository;
import id.bni.nara.module.gamification.repository.QuestTemplateRepository;
import id.bni.nara.module.transfers.repository.BankRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToLongFunction;

@Service
public class AdminService {

    public static final int DEFAULT_AUDIT_PAGE_SIZE = 50;
    public static final int MAX_AUDIT_PAGE_SIZE = 200;

    /** Optional dashboard window used by the Web Admin ({@code ?period=}). */
    public enum AnalyticsPeriod {
        TODAY, LAST_7_DAYS, LAST_30_DAYS;

        public static AnalyticsPeriod parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw AdminSupport.invalid("period", "Period hanya TODAY, LAST_7_DAYS, atau LAST_30_DAYS.");
            }
        }

        OffsetDateTime windowStart(OffsetDateTime now) {
            return switch (this) {
                case TODAY -> now.toLocalDate().atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
                case LAST_7_DAYS -> now.minusDays(7);
                case LAST_30_DAYS -> now.minusDays(30);
            };
        }
    }

    /** A page of security events; {@code pagination} is null when the caller used the original {@code limit} mode. */
    public record SecurityEventPage(List<SecurityEventItemDto> items, Pagination pagination) {}

    private static final Map<String, String> EVENT_SUMMARIES = Map.ofEntries(
            Map.entry("LOGIN_SUCCESS", "Login berhasil"),
            Map.entry("LOGIN_FAILED", "Login gagal"),
            Map.entry("LOGIN_BIOMETRIC", "Login biometrik"),
            Map.entry("BIOMETRIC_ENROLLED", "Biometrik perangkat didaftarkan"),
            Map.entry("PIN_VERIFIED", "PIN terverifikasi"),
            Map.entry("PIN_FAILED", "PIN salah"),
            Map.entry("PIN_LOCKED", "PIN terkunci"),
            Map.entry("REFRESH_REPLAY_DETECTED", "Pemakaian ulang refresh token terdeteksi"),
            Map.entry("PRIVACY_CONSENT_UPDATED", "Izin privasi AI diperbarui"),
            Map.entry("AI_MEMORY_CLEARED", "Memori asisten dihapus"),
            Map.entry("ADMIN_STATUS_UPDATED", "Admin mengubah status pengguna"),
            Map.entry("ADMIN_BANK_CREATED", "Admin menambah bank"),
            Map.entry("ADMIN_BANK_UPDATED", "Admin mengubah bank"),
            Map.entry("ADMIN_TRANSFER_METHOD_UPDATED", "Admin mengubah metode transfer"),
            Map.entry("ADMIN_EWALLET_CREATED", "Admin menambah provider e-wallet"),
            Map.entry("ADMIN_EWALLET_UPDATED", "Admin mengubah provider e-wallet"),
            Map.entry("ADMIN_BADGE_CREATED", "Admin menambah badge"),
            Map.entry("ADMIN_BADGE_UPDATED", "Admin mengubah badge"),
            Map.entry("ADMIN_QUEST_CREATED", "Admin membuat quest"),
            Map.entry("ADMIN_QUEST_UPDATED", "Admin mengubah quest"),
            Map.entry("ADMIN_QUEST_PUBLISHED", "Admin menerbitkan quest")
    );

    private final JdbcTemplate jdbcTemplate;
    private final SecurityEventService securityEventService;
    private final AppUserRepository appUserRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final AuthSessionRepository authSessionRepository;
    private final ObjectMapper objectMapper;
    private final BankRepository bankRepository;
    private final EwalletProviderRepository ewalletProviderRepository;
    private final BadgeDefinitionRepository badgeDefinitionRepository;
    private final QuestTemplateRepository questTemplateRepository;

    public AdminService(
            JdbcTemplate jdbcTemplate,
            SecurityEventService securityEventService,
            AppUserRepository appUserRepository,
            UserCredentialRepository userCredentialRepository,
            AuthSessionRepository authSessionRepository,
            ObjectMapper objectMapper,
            BankRepository bankRepository,
            EwalletProviderRepository ewalletProviderRepository,
            BadgeDefinitionRepository badgeDefinitionRepository,
            QuestTemplateRepository questTemplateRepository
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.securityEventService = securityEventService;
        this.appUserRepository = appUserRepository;
        this.userCredentialRepository = userCredentialRepository;
        this.authSessionRepository = authSessionRepository;
        this.objectMapper = objectMapper;
        this.bankRepository = bankRepository;
        this.ewalletProviderRepository = ewalletProviderRepository;
        this.badgeDefinitionRepository = badgeDefinitionRepository;
        this.questTemplateRepository = questTemplateRepository;
    }

    @Transactional(readOnly = true)
    public AdminOverviewDto getOverview() {
        return getOverview(null);
    }

    @Transactional(readOnly = true)
    public AdminOverviewDto getOverview(AnalyticsPeriod period) {
        // ---------- original all-time figures (unchanged) ----------
        Map<String, Object> userStats = jdbcTemplate.queryForMap(
                """
                SELECT COUNT(*) AS total_cnt,
                       COALESCE(SUM(CASE WHEN status = 'ACTIVE' THEN 1 ELSE 0 END), 0) AS active_cnt,
                       COALESCE(SUM(CASE WHEN status = 'LOCKED' THEN 1 ELSE 0 END), 0) AS locked_cnt
                FROM USERS
                """
        );

        Map<String, Object> txStats = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS cnt, COALESCE(SUM(amount), 0) AS vol FROM v_all_transactions"
        );
        Integer totalQuests = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USER_QUESTS", Integer.class);
        Integer claimedQuests = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USER_QUESTS WHERE status = 'CLAIMED'", Integer.class);

        List<CategoryVolumeDto> topCats = jdbcTemplate.query(
                """
                SELECT category_code, COALESCE(SUM(amount), 0) AS total_amt, COUNT(*) AS cnt
                FROM v_all_transactions
                WHERE entry_type = 'DEBIT'
                GROUP BY category_code
                ORDER BY total_amt DESC
                FETCH FIRST 5 ROWS ONLY
                """,
                (rs, rowNum) -> {
                    String code = rs.getString("category_code");
                    return new CategoryVolumeDto(
                            code,
                            CategoryMetaCatalog.get(code).name(),
                            rs.getBigDecimal("total_amt").longValue(),
                            rs.getInt("cnt")
                    );
                }
        );

        // ---------- Web Admin additions (optional period window) ----------
        OffsetDateTime now = WibTimeUtil.nowWib();
        OffsetDateTime windowStart = period != null ? period.windowStart(now) : null;
        String txWindow = windowStart != null ? " AND created_at >= ?" : "";
        Object[] txWindowArgs = windowStart != null ? new Object[]{windowStart} : new Object[0];

        Integer totalCustomers = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM USERS WHERE role = 'CUSTOMER'", Integer.class);
        Double customerGrowthPct = null;
        if (windowStart != null) {
            Integer newCustomers = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM USERS WHERE role = 'CUSTOMER' AND created_at >= ?", Integer.class, windowStart);
            int before = nz(totalCustomers) - nz(newCustomers);
            customerGrowthPct = before > 0
                    ? Math.round(nz(newCustomers) * 1000.0 / before) / 10.0
                    : (nz(newCustomers) > 0 ? 100.0 : 0.0);
        }

        Map<String, Object> locked = jdbcTemplate.queryForMap(
                """
                SELECT COALESCE(SUM(CASE WHEN c.pin_locked_until > SYSTIMESTAMP THEN 1 ELSE 0 END), 0) AS pin_cnt,
                       COALESCE(SUM(CASE WHEN u.status = 'LOCKED' THEN 1 ELSE 0 END), 0) AS acc_cnt,
                       COALESCE(SUM(CASE WHEN c.pin_locked_until > SYSTIMESTAMP OR u.status = 'LOCKED' THEN 1 ELSE 0 END), 0) AS any_cnt
                FROM USERS u LEFT JOIN USER_CREDENTIALS c ON c.user_id = u.id
                WHERE u.role = 'CUSTOMER'
                """
        );

        Map<String, Object> periodTx = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS cnt, COALESCE(SUM(amount), 0) AS vol FROM v_all_transactions WHERE 1=1" + txWindow,
                txWindowArgs
        );
        List<CategoryAmountDto> volumeByCategory = jdbcTemplate.query(
                """
                SELECT category_code, COALESCE(SUM(amount), 0) AS total_amt
                FROM v_all_transactions
                WHERE entry_type = 'DEBIT'
                """ + txWindow + " GROUP BY category_code ORDER BY total_amt DESC",
                (rs, rowNum) -> new CategoryAmountDto(rs.getString("category_code"), rs.getBigDecimal("total_amt").longValue()),
                txWindowArgs
        );

        Integer activeUserQuests = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM USER_QUESTS WHERE status = 'ACTIVE'", Integer.class);
        Integer claimedInWindow = windowStart != null
                ? jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM USER_QUESTS WHERE status = 'CLAIMED' AND claimed_at >= ?", Integer.class, windowStart)
                : claimedQuests;
        Map<String, Object> templates = jdbcTemplate.queryForMap(
                """
                SELECT COALESCE(SUM(CASE WHEN is_active = 1 THEN 1 ELSE 0 END), 0) AS active_cnt,
                       COALESCE(SUM(CASE WHEN is_active = 1 AND published_at IS NULL THEN 1 ELSE 0 END), 0) AS unpublished_cnt
                FROM QUEST_TEMPLATES
                """
        );

        OffsetDateTime startOfToday = AnalyticsPeriod.TODAY.windowStart(now);
        Integer newCatalogItemsToday = jdbcTemplate.queryForObject(
                """
                SELECT (SELECT COUNT(*) FROM BANKS WHERE created_at >= ?)
                     + (SELECT COUNT(*) FROM EWALLET_PROVIDERS WHERE created_at >= ?)
                     + (SELECT COUNT(*) FROM BADGE_DEFINITIONS WHERE created_at >= ?)
                     + (SELECT COUNT(*) FROM QUEST_TEMPLATES WHERE created_at >= ?)
                FROM DUAL
                """,
                Integer.class, startOfToday, startOfToday, startOfToday, startOfToday
        );

        return new AdminOverviewDto(
                ((Number) userStats.get("TOTAL_CNT")).intValue(),
                ((Number) userStats.get("ACTIVE_CNT")).intValue(),
                ((Number) userStats.get("LOCKED_CNT")).intValue(),
                ((Number) txStats.get("CNT")).intValue(),
                ((Number) txStats.get("VOL")).longValue(),
                totalQuests != null ? totalQuests : 0,
                claimedQuests != null ? claimedQuests : 0,
                topCats,
                period != null ? period.name() : null,
                nz(totalCustomers),
                customerGrowthPct,
                new LockedAccountsDto(
                        ((Number) locked.get("ANY_CNT")).intValue(),
                        ((Number) locked.get("PIN_CNT")).intValue(),
                        ((Number) locked.get("ACC_CNT")).intValue()
                ),
                ((Number) periodTx.get("VOL")).longValue(),
                ((Number) periodTx.get("CNT")).intValue(),
                new QuestOverviewDto(
                        nz(activeUserQuests),
                        nz(claimedInWindow),
                        ((Number) templates.get("ACTIVE_CNT")).intValue(),
                        ((Number) templates.get("UNPUBLISHED_CNT")).intValue()
                ),
                volumeByCategory,
                new MasterDataCountDto(
                        activeInactive(bankRepository::countByIsActive),
                        activeInactive(ewalletProviderRepository::countByIsActive),
                        activeInactive(badgeDefinitionRepository::countByIsActive),
                        activeInactive(questTemplateRepository::countByIsActive)
                ),
                nz(newCatalogItemsToday)
        );
    }

    /** Master-data active/inactive counts via each repository's {@code countByIsActive(Integer)}. */
    private static ActiveInactiveCountDto activeInactive(ToLongFunction<Integer> countByIsActive) {
        return new ActiveInactiveCountDto(
                (int) countByIsActive.applyAsLong(1),
                (int) countByIsActive.applyAsLong(0)
        );
    }

    @Transactional(readOnly = true)
    public AiRoutingMetricsDto getAiMetrics() {
        return getAiMetrics(null);
    }

    @Transactional(readOnly = true)
    public AiRoutingMetricsDto getAiMetrics(AnalyticsPeriod period) {
        OffsetDateTime windowStart = period != null ? period.windowStart(WibTimeUtil.nowWib()) : null;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT routing_tier, COUNT(*) AS cnt, COALESCE(AVG(latency_ms), 0) AS avg_ms
                FROM ASSISTANT_INTENT_LOGS
                """ + (windowStart != null ? " WHERE created_at >= ?" : "") + """

                GROUP BY routing_tier
                ORDER BY cnt DESC
                """,
                windowStart != null ? new Object[]{windowStart} : new Object[0]
        );
        int total = rows.stream().mapToInt(r -> ((Number) r.get("CNT")).intValue()).sum();
        int tier0Count = rows.stream()
                .filter(r -> "TIER_0_GATEWAY".equals(String.valueOf(r.get("ROUTING_TIER"))))
                .mapToInt(r -> ((Number) r.get("CNT")).intValue())
                .sum();

        List<TierBreakdownDto> tiers = rows.stream().map(r -> {
            int cnt = ((Number) r.get("CNT")).intValue();
            double avgMs = Math.round(((Number) r.get("AVG_MS")).doubleValue() * 10.0) / 10.0;
            double share = total > 0 ? Math.round((cnt * 1000.0) / total) / 10.0 : 0.0;
            return new TierBreakdownDto(String.valueOf(r.get("ROUTING_TIER")), cnt, avgMs, share);
        }).toList();

        double savingsPct = total > 0 ? Math.round((tier0Count * 1000.0) / total) / 10.0 : 100.0;
        return new AiRoutingMetricsDto(total, savingsPct, tiers, period != null ? period.name() : null);
    }

    @Transactional(readOnly = true)
    public List<SecurityEventItemDto> getSecurityEvents(String eventType, String userId, int limit) {
        return getSecurityEvents(eventType, userId, null, null, null, null, limit).items();
    }

    /**
     * Original mode: newest {@code limit} events. Paged mode (Web Admin): when {@code page} is given,
     * returns that page plus pagination metadata. {@code from}/{@code to} accept YYYY-MM-DD (WIB day, inclusive)
     * or a full ISO-8601 timestamp.
     */
    @Transactional(readOnly = true)
    public SecurityEventPage getSecurityEvents(
            String eventType, String userId, String from, String to, Integer page, Integer size, int limit
    ) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (eventType != null && !eventType.isBlank()) {
            where.append(" AND e.event_type = ? ");
            params.add(eventType.trim().toUpperCase());
        }
        if (userId != null && !userId.isBlank()) {
            where.append(" AND e.user_id = ? ");
            params.add(userId.trim());
        }
        if (from != null && !from.isBlank()) {
            where.append(" AND e.created_at >= ? ");
            params.add(parseLowerBound(from.trim()));
        }
        if (to != null && !to.isBlank()) {
            String trimmed = to.trim();
            if (isDateOnly(trimmed)) {
                where.append(" AND e.created_at < ? ");
                params.add(LocalDate.parse(trimmed).plusDays(1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime());
            } else {
                where.append(" AND e.created_at <= ? ");
                params.add(OffsetDateTime.parse(trimmed));
            }
        }

        String select = """
                SELECT e.id, e.user_id, e.event_type, e.ip_address, e.detail_json, e.created_at, u.full_name
                FROM SECURITY_EVENTS e
                LEFT JOIN USERS u ON u.id = e.user_id
                """;
        Pagination pagination = null;
        List<Object> queryParams = new ArrayList<>(params);
        String tail;
        if (page != null) {
            int safePage = Math.max(page, 0);
            int safeSize = Math.min(Math.max(size != null ? size : DEFAULT_AUDIT_PAGE_SIZE, 1), MAX_AUDIT_PAGE_SIZE);
            Long total = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM SECURITY_EVENTS e" + where, Long.class, params.toArray());
            pagination = AdminSupport.pagination(safePage, safeSize, total != null ? total : 0L);
            tail = " ORDER BY e.created_at DESC, e.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
            queryParams.add((long) safePage * safeSize);
            queryParams.add(safeSize);
        } else {
            tail = " ORDER BY e.created_at DESC FETCH FIRST ? ROWS ONLY";
            queryParams.add(limit);
        }

        List<SecurityEventItemDto> items = jdbcTemplate.query(
                select + where + tail,
                (rs, rowNum) -> {
                    OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
                    String type = rs.getString("event_type");
                    String detailJson = rs.getString("detail_json");
                    return new SecurityEventItemDto(
                            rs.getLong("id"),
                            rs.getString("user_id"),
                            type,
                            rs.getString("ip_address"),
                            detailJson,
                            WibTimeUtil.toIsoWib(created),
                            rs.getString("full_name"),
                            EVENT_SUMMARIES.getOrDefault(type, type),
                            parseDetail(detailJson)
                    );
                },
                queryParams.toArray()
        );
        return new SecurityEventPage(items, pagination);
    }

    private static boolean isDateOnly(String value) {
        return value.length() == 10 && value.charAt(4) == '-' && value.charAt(7) == '-';
    }

    private static OffsetDateTime parseLowerBound(String value) {
        return isDateOnly(value)
                ? LocalDate.parse(value).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime()
                : OffsetDateTime.parse(value);
    }

    private JsonNode parseDetail(String detailJson) {
        if (detailJson == null || detailJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(detailJson);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    @Transactional
    public UserStatusUpdateResultDto updateUserStatus(
            String adminId, String targetUserId, UpdateUserStatusRequest req
    ) {
        String requestedStatus = req.effectiveStatus();
        boolean unlockPin = req.effectiveUnlockPin();
        if (requestedStatus == null && !unlockPin) {
            throw AdminSupport.invalid("status", "Isi status/accountStatus atau set unlockPin/resetPinLockout.");
        }
        if (adminId != null && adminId.equals(targetUserId)) {
            throw AdminSupport.invalid("userId", "Admin tidak dapat mengubah status akunnya sendiri.");
        }

        OffsetDateTime now = WibTimeUtil.nowWib();

        AppUser user = appUserRepository.findById(targetUserId)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND, ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Pengguna tidak ditemukan."));
        if ("ADMIN".equals(user.getRole())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, ErrorCodeEnum.FORBIDDEN,
                    "Status akun ADMIN tidak dapat diubah dari portal.");
        }
        String previousStatus = user.getStatus();
        String finalStatus = requestedStatus != null ? requestedStatus : previousStatus;
        user.setStatus(finalStatus);
        user.setUpdatedAt(now);

        if (unlockPin) {
            userCredentialRepository.findById(targetUserId).ifPresent(credential -> {
                credential.setPinFailedCount(0);
                credential.setPinLockedUntil(null);
                credential.setUpdatedAt(now);
            });
        }
        if (!UserStatusEnum.ACTIVE.name().equals(finalStatus)) {
            authSessionRepository.revokeAllActiveByUserId(targetUserId, now);
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("adminId", adminId);
        detail.put("status", finalStatus);
        detail.put("unlockPin", unlockPin);
        detail.put("adminUserId", adminId);
        detail.put("targetUserId", targetUserId);
        if (req.reason() != null) {
            detail.put("reason", req.reason());
        }
        Map<String, Object> changes = new LinkedHashMap<>();
        AdminSupport.putChange(changes, "accountStatus", previousStatus, finalStatus);
        if (unlockPin) {
            changes.put("pinLockout", Map.of("from", "RESET_REQUESTED", "to", "CLEARED"));
        }
        detail.put("changes", changes);
        securityEventService.recordSecurityEvent(targetUserId, "ADMIN_STATUS_UPDATED", detail);
        return new UserStatusUpdateResultDto(targetUserId, finalStatus, unlockPin);
    }

    private static int nz(Integer value) {
        return value != null ? value : 0;
    }
}
