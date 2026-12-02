package id.bni.nara.modules.privacy;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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
        return ApiResponse.ok(privacyService.getSettings(principal.userId()));
    }

    @PutMapping
    @Operation(summary = "Perbarui preferensi persetujuan privasi AI")
    public ApiResponse<AssistantPrivacySettingsDto> updatePrivacy(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestBody AssistantPrivacyUpdateRequest request
    ) {
        return ApiResponse.ok("Preferensi privasi UU PDP diperbarui",
                privacyService.updateSettings(principal.userId(), request));
    }

    @PostMapping("/clear-memory")
    @Operation(summary = "Hapus memori percakapan asisten dan catat audit")
    public ApiResponse<AssistantPrivacySettingsDto> clearMemory(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok("Memori percakapan asisten dibersihkan",
                privacyService.clearMemory(principal.userId()));
    }

    public record PrivacyAuditEntryDto(
            String id,
            String timestampLabel,
            String actionLabel
    ) {}

    public record AssistantPrivacySettingsDto(
            boolean allowAnomalyAnalysis,
            boolean allowWrappedAnalytics,
            boolean allowQuestPersonalization,
            String lastConsentUpdatedAt,
            String consentVersion,
            List<PrivacyAuditEntryDto> auditTrail
    ) {}

    public record AssistantPrivacyUpdateRequest(
            Boolean allowAnomalyAnalysis,
            Boolean allowWrappedAnalytics,
            Boolean allowQuestPersonalization
    ) {}
}
