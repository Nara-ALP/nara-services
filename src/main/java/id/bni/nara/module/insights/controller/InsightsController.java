package id.bni.nara.module.insights.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.insights.model.dto.RecapSettingsDto;
import id.bni.nara.module.insights.model.dto.request.InsightFeedbackRequest;
import id.bni.nara.module.insights.model.dto.response.CategoryTransactionsDataDto;
import id.bni.nara.module.insights.model.dto.response.FinancialRecapDataDto;
import id.bni.nara.module.insights.model.dto.response.InsightFeedbackDataDto;
import id.bni.nara.module.insights.model.dto.response.InsightHighlightDataDto;
import id.bni.nara.module.insights.service.InsightsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/insights")
@Tag(name = "Insight & Financial Recap", description = "Highlight produk, Rekap Keuanganmu deterministik, & drill-down kategori")
public class InsightsController {

    private final InsightsService insightsService;

    public InsightsController(InsightsService insightsService) {
        this.insightsService = insightsService;
    }

    @GetMapping("/highlight")
    @Operation(summary = "Highlight insight keuangan aktif")
    public ApiResponse<InsightHighlightDataDto> getHighlight(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.success(insightsService.getHighlight(principal.userId()));
    }

    @PostMapping("/highlight/{id}/feedback")
    @Operation(summary = "Kirim feedback LIKE atau DISLIKE pada highlight")
    public ApiResponse<InsightFeedbackDataDto> submitFeedback(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String id,
            @Valid @RequestBody InsightFeedbackRequest request
    ) {
        return ApiResponse.success(insightsService.submitFeedback(principal.userId(), id, request.feedback()));
    }

    @GetMapping("/recap")
    @Operation(summary = "Rekap keuangan deterministik per periode dan jenis (EXPENSE/INCOME)")
    public ApiResponse<FinancialRecapDataDto> getRecap(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) String period,
            @RequestParam(defaultValue = "ALL") String accountIds,
            @RequestParam(defaultValue = "EXPENSE") String type
    ) {
        return ApiResponse.success(insightsService.getFinancialRecap(principal.userId(), period, accountIds, type));
    }

    @GetMapping("/recap/categories/{categoryCode}")
    @Operation(summary = "Drill-down transaksi per kategori pengeluaran/pemasukan")
    public ApiResponse<CategoryTransactionsDataDto> getCategoryTransactions(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String categoryCode,
            @RequestParam(required = false) String period,
            @RequestParam(defaultValue = "ALL") String accountIds,
            @RequestParam(defaultValue = "EXPENSE") String type
    ) {
        return ApiResponse.success(insightsService.getCategoryTransactions(
                principal.userId(), categoryCode, period, accountIds, type));
    }

    @GetMapping("/recap/settings")
    @Operation(summary = "Ambil pengaturan siklus Rekap Keuanganmu")
    public ApiResponse<RecapSettingsDto> getSettings(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.success(insightsService.getRecapSettings(principal.userId()));
    }

    @PutMapping("/recap/settings")
    @Operation(summary = "Simpan pengaturan siklus Rekap Keuanganmu")
    public ApiResponse<RecapSettingsDto> updateSettings(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody RecapSettingsDto request
    ) {
        return ApiResponse.success(insightsService.updateRecapSettings(principal.userId(), request));
    }
}
