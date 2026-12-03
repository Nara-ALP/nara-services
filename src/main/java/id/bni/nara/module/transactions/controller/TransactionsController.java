package id.bni.nara.module.transactions.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.transactions.model.dto.response.TransactionHistoryDataDto;
import id.bni.nara.module.transactions.service.TransactionsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Transaction History (Bukti Transaksi)", description = "Riwayat mutasi terfilter multi-dimensi")
public class TransactionsController {

    private final TransactionsService transactionsService;

    public TransactionsController(TransactionsService transactionsService) {
        this.transactionsService = transactionsService;
    }

    @GetMapping("/history")
    @Operation(summary = "Daftar Bukti Transaksi dengan filter periode, sumber dana, metode, dan status")
    public ApiResponse<TransactionHistoryDataDto> getHistory(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String sourceIds,
            @RequestParam(required = false) String periodPreset,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String methods,
            @RequestParam(required = false) String statuses
    ) {
        return ApiResponse.success(transactionsService.getHistory(
                principal.userId(), month, sourceIds, periodPreset, startDate, endDate, methods, statuses
        ));
    }
}
