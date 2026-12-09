package id.bni.nara.module.privacy.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.privacy.model.dto.request.AssistantPrivacyUpdateRequest;
import id.bni.nara.module.privacy.model.dto.response.AssistantPrivacySettingsDto;
import id.bni.nara.module.privacy.service.PrivacyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/assistant/privacy")
@Tag(name = "AI Privacy Vault (UU PDP)", description = "Kontrol izin pemrosesan data AI & jejak audit UU PDP No. 27/2022")
public class PrivacyController {

    private final PrivacyService privacyService;

    public PrivacyController(PrivacyService privacyService) {
        this.privacyService = privacyService;
    }

    @GetMapping
    @Operation(summary = "Ambil status persetujuan privasi AI dan riwayat audit")
    public ApiResponse<AssistantPrivacySettingsDto> getPrivacy(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.success(privacyService.getSettings(principal.userId()));
    }

    @PutMapping
    @Operation(summary = "Perbarui preferensi persetujuan privasi AI")
    public ApiResponse<AssistantPrivacySettingsDto> updatePrivacy(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestBody AssistantPrivacyUpdateRequest request
    ) {
        return ApiResponse.success(privacyService.updateSettings(principal.userId(), request));
    }

    @PostMapping("/clear-memory")
    @Operation(summary = "Hapus memori percakapan asisten dan catat audit")
    public ApiResponse<AssistantPrivacySettingsDto> clearMemory(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.success(privacyService.clearMemory(principal.userId()));
    }
}
