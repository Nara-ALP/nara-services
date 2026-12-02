package id.bni.nara.modules.assistant;

import id.bni.nara.common.api.ApiException;
import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.api.ErrorCode;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.modules.assistant.AssistantDtos.*;
import id.bni.nara.modules.transfers.TransfersDtos.TransferReceiptDataDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/assistant")
@Tag(name = "Sahabat Wondr Assistant (MVP-01..04)", description = "Chat NLU, 4 Pengaman HITL, Voice Stateless, & Top-Up E-Wallet")
public class AssistantController {

    private final AssistantService assistantService;

    public AssistantController(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @PostMapping("/chat")
    @Operation(summary = "Proses perintah bahasa alami (Tier-0 Fast Router + Pluggable LLM Read-Only)")
    public ApiResponse<AssistantChatResponse> chat(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody AssistantChatRequest request
    ) {
        return ApiResponse.ok(assistantService.chat(principal.userId(), request, "TEXT"));
    }

    @PostMapping(value = "/voice/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Transkripsi audio suara stateless di RAM (0 BLOB)")
    public ApiResponse<AssistantVoiceTranscribeResponse> transcribeVoice(
            @RequestPart("audio") MultipartFile audio,
            @RequestParam("sessionId") String sessionId,
            @RequestParam(value = "durationSec", required = false) String durationSec
    ) {
        byte[] bytes = readAudioBytes(audio);
        Integer dur = parseDuration(durationSec);
        return ApiResponse.ok("Audio berhasil ditranskripsi",
                assistantService.transcribeVoice(bytes, audio.getOriginalFilename(), audio.getContentType(), dur));
    }

    @PostMapping(value = "/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Endpoint gabungan STT + NLU (Fallback One-Step Voice)")
    public ApiResponse<AssistantVoiceResponse> voiceOneStep(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestPart("audio") MultipartFile audio,
            @RequestParam("sessionId") String sessionId,
            @RequestParam(value = "durationSec", required = false) String durationSec,
            @RequestParam(value = "preferredSourceAccountId", required = false) String preferredSourceAccountId
    ) {
        byte[] bytes = readAudioBytes(audio);
        Integer dur = parseDuration(durationSec);
        return ApiResponse.ok("Perintah suara berhasil diproses",
                assistantService.processVoiceOneStep(
                        principal.userId(), sessionId, bytes, audio.getOriginalFilename(),
                        audio.getContentType(), dur, preferredSourceAccountId
                ));
    }

    @PostMapping("/topup-bill/execute")
    @Operation(summary = "Eksekusi top-up e-wallet atomik dengan Idempotency-Key & PIN HITL")
    public ApiResponse<TransferReceiptDataDto> executeTopupBill(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody AssistantTopupBillExecuteRequest request,
            HttpServletRequest httpRequest
    ) {
        return ApiResponse.ok("Top-up e-wallet berhasil",
                assistantService.executeTopupBill(
                        principal.userId(), idempotencyKey, request, principal.sessionId(), httpRequest.getRemoteAddr()
                ));
    }

    private byte[] readAudioBytes(MultipartFile audio) {
        if (audio == null || audio.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "File audio tidak boleh kosong.");
        }
        try {
            return audio.getBytes();
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Gagal membaca stream audio.");
        }
    }

    private Integer parseDuration(String durationSec) {
        if (durationSec == null || durationSec.isBlank()) return null;
        try {
            return Integer.parseInt(durationSec.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
