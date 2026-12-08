package id.bni.nara.module.admin.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.admin.model.dto.request.EwalletProviderCreateRequest;
import id.bni.nara.module.admin.model.dto.request.EwalletProviderUpdateRequest;
import id.bni.nara.module.admin.model.dto.response.EwalletProviderAdminDto;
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
@RequestMapping("/api/v1/admin/ewallet-providers")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin — E-wallet", description = "Kelola provider e-wallet (Khusus ADMIN)")
public class AdminEwalletProviderController {

    private final AdminCatalogService catalogService;

    public AdminEwalletProviderController(AdminCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    @Operation(summary = "Daftar provider e-wallet + jumlah akun tertaut")
    public ApiResponse<List<EwalletProviderAdminDto>> listProviders() {
        return ApiResponse.success(catalogService.listEwalletProviders());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tambah provider e-wallet (kode & alias unik)")
    public ApiResponse<EwalletProviderAdminDto> createProvider(
            @AuthenticationPrincipal AuthPrincipal admin,
            @Valid @RequestBody EwalletProviderCreateRequest request
    ) {
        return ApiResponse.success(catalogService.createEwalletProvider(admin.userId(), request));
    }

    @PutMapping("/{providerCode}")
    @Operation(summary = "Ubah provider e-wallet / aktif-nonaktifkan")
    public ApiResponse<EwalletProviderAdminDto> updateProvider(
            @AuthenticationPrincipal AuthPrincipal admin,
            @PathVariable String providerCode,
            @Valid @RequestBody EwalletProviderUpdateRequest request
    ) {
        return ApiResponse.success(catalogService.updateEwalletProvider(admin.userId(), providerCode, request));
    }
}
