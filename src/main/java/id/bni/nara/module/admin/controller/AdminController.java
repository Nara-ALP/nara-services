package id.bni.nara.module.admin.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.admin.model.dto.request.UpdateUserStatusRequest;
import id.bni.nara.module.admin.model.dto.response.AdminOverviewDto;
import id.bni.nara.module.admin.model.dto.response.AiRoutingMetricsDto;
import id.bni.nara.module.admin.model.dto.response.SecurityEventItemDto;
import id.bni.nara.module.admin.model.dto.response.UserStatusUpdateResultDto;
import id.bni.nara.module.admin.service.AdminService;
import id.bni.nara.module.admin.service.AdminService.AnalyticsPeriod;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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
    public ApiResponse<AdminOverviewDto> getAnalyticsOverview(
            @Parameter(description = "Opsional: TODAY | LAST_7_DAYS | LAST_30_DAYS")
            @RequestParam(required = false) String period
    ) {
        return ApiResponse.success(adminService.getOverview(AnalyticsPeriod.parse(period)));
    }

    @GetMapping("/ai/routing-metrics")
    @Operation(summary = "Metrik distribusi Tier-0 vs Tier-1/2 AI dan rata-rata latensi")
    public ApiResponse<AiRoutingMetricsDto> getAiMetrics(
            @Parameter(description = "Opsional: TODAY | LAST_7_DAYS | LAST_30_DAYS")
            @RequestParam(required = false) String period
    ) {
        return ApiResponse.success(adminService.getAiMetrics(AnalyticsPeriod.parse(period)));
    }

    @GetMapping("/audit/security-events")
    @Operation(summary = "Daftar jejak audit keamanan append-only",
            description = "Tanpa `page`: perilaku lama (`limit` terbaru). Dengan `page`: mode paginasi + metadata `pagination`.")
    public ApiResponse<List<SecurityEventItemDto>> getSecurityEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String userId,
            @RequestParam(defaultValue = "50") int limit,
            @Parameter(description = "Opsional: YYYY-MM-DD (WIB) atau ISO-8601") @RequestParam(required = false) String from,
            @Parameter(description = "Opsional: YYYY-MM-DD (WIB, inklusif) atau ISO-8601") @RequestParam(required = false) String to,
            @Parameter(description = "Opsional, 0-based. Mengaktifkan mode paginasi") @RequestParam(required = false) Integer page,
            @Parameter(description = "Opsional, default 50, maks 200") @RequestParam(required = false) Integer size
    ) {
        AdminService.SecurityEventPage result = adminService.getSecurityEvents(
                eventType, userId, from, to, page, size, Math.min(Math.max(limit, 1), AdminService.MAX_AUDIT_PAGE_SIZE));
        return result.pagination() != null
                ? ApiResponse.success(result.items(), result.pagination())
                : ApiResponse.success(result.items());
    }

    @PatchMapping("/users/{userId}/status")
    @Operation(summary = "Ubah status pengguna atau buka blokir PIN (RBAC ADMIN)")
    public ApiResponse<UserStatusUpdateResultDto> updateUserStatus(
            @AuthenticationPrincipal AuthPrincipal adminPrincipal,
            @PathVariable String userId,
            @Valid @RequestBody UpdateUserStatusRequest request
    ) {
        return ApiResponse.success(adminService.updateUserStatus(adminPrincipal.userId(), userId, request));
    }
}
