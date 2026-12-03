package id.bni.nara.module.admin.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.admin.model.dto.request.UpdateUserStatusRequest;
import id.bni.nara.module.admin.model.dto.response.AdminOverviewDto;
import id.bni.nara.module.admin.model.dto.response.AiRoutingMetricsDto;
import id.bni.nara.module.admin.model.dto.response.SecurityEventItemDto;
import id.bni.nara.module.admin.model.dto.response.UserStatusUpdateResultDto;
import id.bni.nara.module.admin.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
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
    public ApiResponse<AdminOverviewDto> getAnalyticsOverview() {
        return ApiResponse.success(adminService.getOverview());
    }

    @GetMapping("/ai/routing-metrics")
    @Operation(summary = "Metrik distribusi Tier-0 vs Tier-1/2 AI dan rata-rata latensi")
    public ApiResponse<AiRoutingMetricsDto> getAiMetrics() {
        return ApiResponse.success(adminService.getAiMetrics());
    }

    @GetMapping("/audit/security-events")
    @Operation(summary = "Daftar jejak audit keamanan append-only")
    public ApiResponse<List<SecurityEventItemDto>> getSecurityEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String userId,
            @RequestParam(defaultValue = "50") int limit
    ) {
        return ApiResponse.success(adminService.getSecurityEvents(eventType, userId, Math.min(Math.max(limit, 1), 200)));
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
