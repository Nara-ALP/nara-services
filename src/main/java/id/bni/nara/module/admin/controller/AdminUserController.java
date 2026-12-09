package id.bni.nara.module.admin.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.module.admin.model.dto.response.AdminUserItemDto;
import id.bni.nara.module.admin.service.AdminUserQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Read endpoints for the Nasabah page. Status changes stay on PATCH /admin/users/{userId}/status (AdminController). */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin — Nasabah", description = "Direktori pengguna untuk portal admin (Khusus ADMIN)")
public class AdminUserController {

    private final AdminUserQueryService userQueryService;

    public AdminUserController(AdminUserQueryService userQueryService) {
        this.userQueryService = userQueryService;
    }

    @GetMapping
    @Operation(summary = "Daftar pengguna (cari nama/email/ID, filter status & role, paginasi)")
    public ApiResponse<List<AdminUserItemDto>> listUsers(
            @RequestParam(required = false) String q,
            @Parameter(description = "ACTIVE | LOCKED | CLOSED | PIN_LOCKED") @RequestParam(required = false) String status,
            @Parameter(description = "ADMIN | CUSTOMER") @RequestParam(required = false) String role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + AdminUserQueryService.DEFAULT_PAGE_SIZE) int size
    ) {
        AdminUserQueryService.UserPage result = userQueryService.listUsers(q, status, role, page, size);
        return ApiResponse.success(result.items(), result.pagination());
    }

    @GetMapping("/status-counts")
    @Operation(summary = "Jumlah pengguna per status (ALL, ACTIVE, LOCKED, CLOSED, PIN_LOCKED)")
    public ApiResponse<Map<String, Integer>> statusCounts() {
        return ApiResponse.success(userQueryService.statusCounts());
    }
}
