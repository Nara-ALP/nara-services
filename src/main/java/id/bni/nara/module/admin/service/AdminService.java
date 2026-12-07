package id.bni.nara.module.admin.service;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.dto.request.UpdateUserStatusRequest;
import id.bni.nara.module.admin.model.dto.response.AdminOverviewDto;
import id.bni.nara.module.admin.model.dto.response.AiRoutingMetricsDto;
import id.bni.nara.module.admin.model.dto.response.CategoryVolumeDto;
import id.bni.nara.module.admin.model.dto.response.SecurityEventItemDto;
import id.bni.nara.module.admin.model.dto.response.TierBreakdownDto;
import id.bni.nara.module.admin.model.dto.response.UserStatusUpdateResultDto;
import id.bni.nara.module.auth.model.constants.UserStatusEnum;
import id.bni.nara.module.auth.model.entity.AppUser;
import id.bni.nara.module.auth.repository.AppUserRepository;
import id.bni.nara.module.auth.repository.AuthSessionRepository;
import id.bni.nara.module.auth.repository.UserCredentialRepository;
import id.bni.nara.module.auth.service.SecurityEventService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdminService {

    private final JdbcTemplate jdbcTemplate;
    private final SecurityEventService securityEventService;
    private final AppUserRepository appUserRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final AuthSessionRepository authSessionRepository;

    public AdminService(
            JdbcTemplate jdbcTemplate,
            SecurityEventService securityEventService,
            AppUserRepository appUserRepository,
            UserCredentialRepository userCredentialRepository,
            AuthSessionRepository authSessionRepository
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.securityEventService = securityEventService;
        this.appUserRepository = appUserRepository;
        this.userCredentialRepository = userCredentialRepository;
        this.authSessionRepository = authSessionRepository;
    }

    @Transactional(readOnly = true)
    public AdminOverviewDto getOverview() {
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

        return new AdminOverviewDto(
                ((Number) userStats.get("TOTAL_CNT")).intValue(),
                ((Number) userStats.get("ACTIVE_CNT")).intValue(),
                ((Number) userStats.get("LOCKED_CNT")).intValue(),
                ((Number) txStats.get("CNT")).intValue(),
                ((Number) txStats.get("VOL")).longValue(),
                totalQuests != null ? totalQuests : 0,
                claimedQuests != null ? claimedQuests : 0,
                topCats
        );
    }

    @Transactional(readOnly = true)
    public AiRoutingMetricsDto getAiMetrics() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT routing_tier, COUNT(*) AS cnt, COALESCE(AVG(latency_ms), 0) AS avg_ms
                FROM ASSISTANT_INTENT_LOGS
                GROUP BY routing_tier
                ORDER BY cnt DESC
                """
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
        return new AiRoutingMetricsDto(total, savingsPct, tiers);
    }

    @Transactional(readOnly = true)
    public List<SecurityEventItemDto> getSecurityEvents(String eventType, String userId, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, user_id, event_type, ip_address, detail_json, created_at
                FROM SECURITY_EVENTS
                WHERE 1=1
                """);
        var params = new java.util.ArrayList<Object>();
        if (eventType != null && !eventType.isBlank()) {
            sql.append(" AND event_type = ? ");
            params.add(eventType.trim().toUpperCase());
        }
        if (userId != null && !userId.isBlank()) {
            sql.append(" AND user_id = ? ");
            params.add(userId.trim());
        }
        sql.append(" ORDER BY created_at DESC FETCH FIRST ? ROWS ONLY");
        params.add(limit);

        return jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> {
                    OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
                    return new SecurityEventItemDto(
                            rs.getLong("id"),
                            rs.getString("user_id"),
                            rs.getString("event_type"),
                            rs.getString("ip_address"),
                            rs.getString("detail_json"),
                            WibTimeUtil.toIsoWib(created)
                    );
                },
                params.toArray()
        );
    }

    @Transactional
    public UserStatusUpdateResultDto updateUserStatus(
            String adminId, String targetUserId, UpdateUserStatusRequest req
    ) {
        OffsetDateTime now = WibTimeUtil.nowWib();

        AppUser user = appUserRepository.findById(targetUserId)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND, ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Pengguna tidak ditemukan."));
        user.setStatus(req.status());
        user.setUpdatedAt(now);

        if (req.unlockPin()) {
            userCredentialRepository.findById(targetUserId).ifPresent(credential -> {
                credential.setPinFailedCount(0);
                credential.setPinLockedUntil(null);
                credential.setUpdatedAt(now);
            });
        }
        if (!UserStatusEnum.ACTIVE.name().equals(req.status())) {
            authSessionRepository.revokeAllActiveByUserId(targetUserId, now);
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("adminId", adminId);
        detail.put("status", req.status());
        detail.put("unlockPin", req.unlockPin());
        securityEventService.recordSecurityEvent(targetUserId, "ADMIN_STATUS_UPDATED", detail);
        return new UserStatusUpdateResultDto(targetUserId, req.status(), req.unlockPin());
    }
}
