package id.bni.nara.module.admin.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.admin.model.dto.request.BadgeCreateRequest;
import id.bni.nara.module.admin.model.dto.request.BadgeUpdateRequest;
import id.bni.nara.module.admin.model.dto.response.BadgeAdminDto;
import id.bni.nara.module.admin.service.AdminCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/badges")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin — Badge", description = "Kelola katalog badge (Khusus ADMIN)")
public class AdminBadgeController {

    private final AdminCatalogService catalogService;

    public AdminBadgeController(AdminCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    @Operation(summary = "Daftar badge (filter tier, default hanya yang aktif)")
    public ApiResponse<List<BadgeAdminDto>> listBadges(
            @RequestParam(required = false) String tier,
            @RequestParam(defaultValue = "false") boolean includeInactive
    ) {
        return ApiResponse.success(catalogService.listBadges(tier, includeInactive));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tambah badge baru (kode unik)")
    public ApiResponse<BadgeAdminDto> createBadge(
            @AuthenticationPrincipal AuthPrincipal admin,
            @Valid @RequestBody BadgeCreateRequest request
    ) {
        return ApiResponse.success(catalogService.createBadge(admin.userId(), request));
    }

    @PutMapping("/{badgeCode}")
    @Operation(summary = "Ubah badge / aktif-nonaktifkan (tampilan badge nasabah ikut diperbarui)")
    public ApiResponse<BadgeAdminDto> updateBadge(
            @AuthenticationPrincipal AuthPrincipal admin,
            @PathVariable String badgeCode,
            @Valid @RequestBody BadgeUpdateRequest request
    ) {
        return ApiResponse.success(catalogService.updateBadge(admin.userId(), badgeCode, request));
    }
}
