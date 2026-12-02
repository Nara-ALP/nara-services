package id.bni.nara.modules.compat;

import id.bni.nara.common.api.ApiException;
import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.api.ErrorCode;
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
        return ApiResponse.ok(List.of());
    }

    @PostMapping("/assistant/recurring")
    public ApiResponse<Map<String, Object>> createRecurring(@RequestBody Map<String, Object> body) {
        throw new ApiException(ErrorCode.FEATURE_MAINTENANCE,
                "Penjadwalan transaksi rutin otomatis belum diaktifkan pada MVP saat ini.");
    }

    @PostMapping("/assistant/split-bill")
    public ApiResponse<Map<String, Object>> createSplitBill(@RequestBody Map<String, Object> body) {
        throw new ApiException(ErrorCode.FEATURE_MAINTENANCE,
                "Fitur Split Bill tersedia sebagai konsep prototype dan belum aktif di environment produksi.");
    }

    @PostMapping("/assistant/split-bill/scan-receipt")
    public ApiResponse<Map<String, Object>> scanReceipt(@RequestBody(required = false) Map<String, Object> body) {
        throw new ApiException(ErrorCode.FEATURE_MAINTENANCE,
                "OCR Struk Split Bill berada di luar lingkup MVP produksi.");
    }

    @PostMapping("/qris/pay")
    public ApiResponse<Map<String, Object>> qrisPay(@RequestBody Map<String, Object> body) {
        throw new ApiException(ErrorCode.FEATURE_MAINTENANCE,
                "Pembayaran kasir QRIS hadir sebagai konsep bisnis ekosistem dan belum diaktifkan pada MVP.");
    }
}
