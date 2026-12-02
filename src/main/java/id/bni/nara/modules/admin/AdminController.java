package id.bni.nara.modules.admin;

import id.bni.nara.common.api.ApiException;
import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.api.ErrorCode;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.modules.auth.SecurityEventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Analytics & RBAC", description = "Dashboard analitik, AI routing metrics, & audit keamanan (Khusus ADMIN)")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/analytics/overview")
    @Operation(summary = "Ringkasan analitik sistem untuk Dashboard Admin")
    public ApiResponse<AdminDtos.AdminOverviewDto> getAnalyticsOverview() {
        return ApiResponse.ok(adminService.getOverview());
    }

    @GetMapping("/ai/routing-metrics")
    @Operation(summary = "Metrik distribusi Tier-0 vs Tier-1/2 AI dan rata-rata latensi")
    public ApiResponse<AdminDtos.AiRoutingMetricsDto> getAiMetrics() {
        return ApiResponse.ok(adminService.getAiMetrics());
    }

    @GetMapping("/audit/security-events")
    @Operation(summary = "Daftar jejak audit keamanan append-only")
    public ApiResponse<List<AdminDtos.SecurityEventItemDto>> getSecurityEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String userId,
            @RequestParam(defaultValue = "50") int limit
    ) {
        return ApiResponse.ok(adminService.getSecurityEvents(eventType, userId, Math.min(Math.max(limit, 1), 200)));
    }

    @PatchMapping("/users/{userId}/status")
    @Operation(summary = "Ubah status pengguna atau buka blokir PIN (RBAC ADMIN)")
    public ApiResponse<AdminDtos.UserStatusUpdateResultDto> updateUserStatus(
            @AuthenticationPrincipal AuthPrincipal adminPrincipal,
            @PathVariable String userId,
            @Valid @RequestBody AdminDtos.UpdateUserStatusRequest request
    ) {
        return ApiResponse.ok("Status pengguna diperbarui",
                adminService.updateUserStatus(adminPrincipal.userId(), userId, request));
    }
}

final class AdminDtos {
    private AdminDtos() {}

    public record CategoryVolumeDto(String categoryCode, String categoryName, long totalAmount, int txCount) {}
    public record AdminOverviewDto(
            int totalUsers, int activeUsers, int lockedUsers,
            int totalSuccessTransactions, long totalTransactionVolume,
            int totalQuests, int claimedQuests,
            List<CategoryVolumeDto> topCategories
    ) {}

    public record TierBreakdownDto(String routingTier, int requestCount, double avgLatencyMs, double sharePct) {}
    public record AiRoutingMetricsDto(int totalAiRequests, double tier0SavingsPct, List<TierBreakdownDto> tiers) {}

    public record SecurityEventItemDto(
            long id, String userId, String eventType, String ipAddress, String detailJson, String createdAt
    ) {}

    public record UpdateUserStatusRequest(
            @NotBlank @Pattern(regexp = "ACTIVE|LOCKED|CLOSED") String status,
            boolean unlockPin
    ) {}

    public record UserStatusUpdateResultDto(String userId, String status, boolean pinUnlocked) {}
}

@Service
class AdminService {

    private final JdbcTemplate jdbcTemplate;
    private final SecurityEventService securityEventService;

    AdminService(JdbcTemplate jdbcTemplate, SecurityEventService securityEventService) {
        this.jdbcTemplate = jdbcTemplate;
        this.securityEventService = securityEventService;
    }

    @Transactional(readOnly = true)
    public AdminDtos.AdminOverviewDto getOverview() {
        Integer totalUsers = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USERS", Integer.class);
        Integer activeUsers = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USERS WHERE status = 'ACTIVE'", Integer.class);
        Integer lockedUsers = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USERS WHERE status = 'LOCKED'", Integer.class);

        Map<String, Object> txStats = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS cnt, COALESCE(SUM(amount), 0) AS vol FROM v_all_transactions"
        );
        Integer totalQuests = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USER_QUESTS", Integer.class);
        Integer claimedQuests = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USER_QUESTS WHERE status = 'CLAIMED'", Integer.class);

        List<AdminDtos.CategoryVolumeDto> topCats = jdbcTemplate.query(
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
                    return new AdminDtos.CategoryVolumeDto(
                            code,
                            CategoryMetaCatalog.get(code).name(),
                            rs.getBigDecimal("total_amt").longValue(),
                            rs.getInt("cnt")
                    );
                }
        );

        return new AdminDtos.AdminOverviewDto(
                totalUsers != null ? totalUsers : 0,
                activeUsers != null ? activeUsers : 0,
                lockedUsers != null ? lockedUsers : 0,
                ((Number) txStats.get("CNT")).intValue(),
                ((Number) txStats.get("VOL")).longValue(),
                totalQuests != null ? totalQuests : 0,
                claimedQuests != null ? claimedQuests : 0,
                topCats
        );
    }

    @Transactional(readOnly = true)
    public AdminDtos.AiRoutingMetricsDto getAiMetrics() {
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

        List<AdminDtos.TierBreakdownDto> tiers = rows.stream().map(r -> {
            int cnt = ((Number) r.get("CNT")).intValue();
            double avgMs = Math.round(((Number) r.get("AVG_MS")).doubleValue() * 10.0) / 10.0;
            double share = total > 0 ? Math.round((cnt * 1000.0) / total) / 10.0 : 0.0;
            return new AdminDtos.TierBreakdownDto(String.valueOf(r.get("ROUTING_TIER")), cnt, avgMs, share);
        }).toList();

        double savingsPct = total > 0 ? Math.round((tier0Count * 1000.0) / total) / 10.0 : 100.0;
        return new AdminDtos.AiRoutingMetricsDto(total, savingsPct, tiers);
    }

    @Transactional(readOnly = true)
    public List<AdminDtos.SecurityEventItemDto> getSecurityEvents(String eventType, String userId, int limit) {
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
                    return new AdminDtos.SecurityEventItemDto(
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
    public AdminDtos.UserStatusUpdateResultDto updateUserStatus(
            String adminId, String targetUserId, AdminDtos.UpdateUserStatusRequest req
    ) {
        int updated = jdbcTemplate.update(
                "UPDATE USERS SET status = ?, updated_at = ? WHERE id = ?",
                req.status(), Timestamp.from(WibTimeUtil.nowWib().toInstant()), targetUserId
        );
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.RECIPIENT_NOT_FOUND, "Pengguna tidak ditemukan.");
        }
        if (req.unlockPin()) {
            jdbcTemplate.update(
                    "UPDATE USER_CREDENTIALS SET pin_failed_count = 0, pin_locked_until = NULL, updated_at = ? WHERE user_id = ?",
                    Timestamp.from(WibTimeUtil.nowWib().toInstant()), targetUserId
            );
        }
        securityEventService.log(targetUserId, "ADMIN_STATUS_UPDATED",
                "{\"adminId\":\"" + adminId + "\",\"status\":\"" + req.status() + "\",\"unlockPin\":" + req.unlockPin() + "}");
        return new AdminDtos.UserStatusUpdateResultDto(targetUserId, req.status(), req.unlockPin());
    }
}
