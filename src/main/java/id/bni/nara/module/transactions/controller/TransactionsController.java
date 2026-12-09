package id.bni.nara.module.transactions.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.transactions.model.dto.internal.TransactionHistoryPageResult;
import id.bni.nara.module.transactions.model.dto.response.TransactionHistoryDataDto;
import id.bni.nara.module.transactions.service.TransactionsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
@Tag(name = "Transaction History (Bukti Transaksi)", description = "Riwayat mutasi terfilter multi-dimensi")
public class TransactionsController {

    private final TransactionsService transactionsService;

    @GetMapping("/history")
    @Operation(summary = "Daftar Bukti Transaksi dengan filter periode, sumber dana, metode, status, dan paginasi")
    public ApiResponse<TransactionHistoryDataDto> getTransactionHistory(
            @AuthenticationPrincipal AuthPrincipal authenticatedUser,
            @RequestParam(name = "month", required = false) String month,
            @RequestParam(name = "sourceIds", required = false) String sourceIds,
            @RequestParam(name = "periodPreset", required = false) String periodPreset,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate,
            @RequestParam(name = "methods", required = false) String methods,
            @RequestParam(name = "statuses", required = false) String statuses,
            @Parameter(description = "Indeks halaman 0-based (opsional, default 0)")
            @RequestParam(name = "page", required = false) Integer page,
            @Parameter(description = "Ukuran halaman (opsional, default 50, maks 200)")
            @RequestParam(name = "size", required = false) Integer size
    ) {
        TransactionHistoryPageResult result = transactionsService.getTransactionHistory(
                authenticatedUser.userId(),
                month,
                sourceIds,
                periodPreset,
                startDate,
                endDate,
                methods,
                statuses,
                page,
                size
        );
        return ApiResponse.success(result.data(), result.pagination());
    }
}
