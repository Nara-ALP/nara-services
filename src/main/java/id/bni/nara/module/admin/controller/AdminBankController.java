package id.bni.nara.module.admin.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.admin.model.dto.request.BankCreateRequest;
import id.bni.nara.module.admin.model.dto.request.BankUpdateRequest;
import id.bni.nara.module.admin.model.dto.request.TransferMethodUpdateRequest;
import id.bni.nara.module.admin.model.dto.response.BankAdminDto;
import id.bni.nara.module.admin.model.dto.response.TransferMethodAdminDto;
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
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin — Bank & Transfer", description = "Kelola bank tujuan & metode transfer (Khusus ADMIN)")
public class AdminBankController {

    private final AdminCatalogService catalogService;

    public AdminBankController(AdminCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/banks")
    @Operation(summary = "Daftar bank (cari kode/nama, filter aktif)")
    public ApiResponse<List<BankAdminDto>> listBanks(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean isActive
    ) {
        return ApiResponse.success(catalogService.listBanks(q, isActive));
    }

    @PostMapping("/banks")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tambah bank baru (kode unik, 409 jika duplikat)")
    public ApiResponse<BankAdminDto> createBank(
            @AuthenticationPrincipal AuthPrincipal admin,
            @Valid @RequestBody BankCreateRequest request
    ) {
        return ApiResponse.success(catalogService.createBank(admin.userId(), request));
    }

    @PutMapping("/banks/{bankCode}")
    @Operation(summary = "Ubah bank / aktif-nonaktifkan (bank home tidak boleh dinonaktifkan)")
    public ApiResponse<BankAdminDto> updateBank(
            @AuthenticationPrincipal AuthPrincipal admin,
            @PathVariable String bankCode,
            @Valid @RequestBody BankUpdateRequest request
    ) {
        return ApiResponse.success(catalogService.updateBank(admin.userId(), bankCode, request));
    }

    @GetMapping("/transfer-methods")
    @Operation(summary = "Daftar metode transfer beserta biaya & limit")
    public ApiResponse<List<TransferMethodAdminDto>> listTransferMethods() {
        return ApiResponse.success(catalogService.listTransferMethods());
    }

    @PutMapping("/transfer-methods/{methodCode}")
    @Operation(summary = "Ubah biaya, limit, dan status metode transfer")
    public ApiResponse<TransferMethodAdminDto> updateTransferMethod(
            @AuthenticationPrincipal AuthPrincipal admin,
            @PathVariable String methodCode,
            @Valid @RequestBody TransferMethodUpdateRequest request
    ) {
        return ApiResponse.success(catalogService.updateTransferMethod(admin.userId(), methodCode, request));
    }
}
