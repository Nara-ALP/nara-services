package id.bni.nara.module.compat.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Prototype Compatibility", description = "Fallback aman untuk fitur prototype di luar MVP inti (Split Bill, Jadwal Rutin, QRIS)")
public class CompatController {

    @GetMapping("/assistant/recurring")
    @Operation(summary = "Daftar jadwal transaksi rutin (prototype stub)")
    public ApiResponse<List<Object>> getRecurring(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.success(List.of());
    }

    @PostMapping("/assistant/recurring")
    @Operation(summary = "Buat jadwal transaksi rutin (prototype stub - 503 FEATURE_MAINTENANCE)", deprecated = true)
    public ApiResponse<Map<String, Object>> createRecurring(@RequestBody Map<String, Object> body) {
        throw new BusinessException(ErrorCodeEnum.FEATURE_MAINTENANCE,
                "Penjadwalan transaksi rutin otomatis belum diaktifkan pada MVP saat ini.");
    }

    @PostMapping("/assistant/split-bill")
    @Operation(summary = "Buat split bill (prototype stub - 503 FEATURE_MAINTENANCE)", deprecated = true)
    public ApiResponse<Map<String, Object>> createSplitBill(@RequestBody Map<String, Object> body) {
        throw new BusinessException(ErrorCodeEnum.FEATURE_MAINTENANCE,
                "Fitur Split Bill tersedia sebagai konsep prototype dan belum aktif di environment produksi.");
    }

    @PostMapping("/assistant/split-bill/scan-receipt")
    @Operation(summary = "OCR struk split bill (prototype stub - 503 FEATURE_MAINTENANCE)", deprecated = true)
    public ApiResponse<Map<String, Object>> scanReceipt(@RequestBody(required = false) Map<String, Object> body) {
        throw new BusinessException(ErrorCodeEnum.FEATURE_MAINTENANCE,
                "OCR Struk Split Bill berada di luar lingkup MVP produksi.");
    }

    @PostMapping("/qris/pay")
    @Operation(summary = "Pembayaran kasir QRIS (prototype stub - 503 FEATURE_MAINTENANCE)", deprecated = true)
    public ApiResponse<Map<String, Object>> qrisPay(@RequestBody Map<String, Object> body) {
        throw new BusinessException(ErrorCodeEnum.FEATURE_MAINTENANCE,
                "Pembayaran kasir QRIS hadir sebagai konsep bisnis ekosistem dan belum diaktifkan pada MVP.");
    }
}
