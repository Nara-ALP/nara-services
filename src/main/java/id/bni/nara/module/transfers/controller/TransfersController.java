package id.bni.nara.module.transfers.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.transfers.model.dto.request.SaveRecipientRequest;
import id.bni.nara.module.transfers.model.dto.request.TransferExecuteRequest;
import id.bni.nara.module.transfers.model.dto.request.TransferInquiryRequest;
import id.bni.nara.module.transfers.model.dto.response.BankItemDto;
import id.bni.nara.module.transfers.model.dto.response.RecipientsListDataDto;
import id.bni.nara.module.transfers.model.dto.response.SaveRecipientDataDto;
import id.bni.nara.module.transfers.model.dto.response.TransferInquiryDataDto;
import id.bni.nara.module.transfers.model.dto.response.TransferReceiptDataDto;
import id.bni.nara.module.transfers.service.TransfersService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/transfers")
@Tag(name = "Transfers & Recipients", description = "CRUD Penerima, Daftar Bank, Inquiry Draft 5m, & Eksekusi Atomik HITL")
public class TransfersController {

    private final TransfersService transfersService;

    public TransfersController(TransfersService transfersService) {
        this.transfersService = transfersService;
    }

    @GetMapping("/banks")
    @Operation(summary = "Daftar bank tujuan yang didukung")
    public ApiResponse<List<BankItemDto>> getBanks() {
        return ApiResponse.success(transfersService.getBanks());
    }

    @GetMapping("/recipients")
    @Operation(summary = "Daftar penerima (tab saved atau recent) dengan pencarian")
    public ApiResponse<RecipientsListDataDto> getRecipients(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(defaultValue = "saved") String tab,
            @RequestParam(required = false) String q
    ) {
        return ApiResponse.success(transfersService.getRecipients(principal.userId(), tab, q));
    }

    @PostMapping("/recipients")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Simpan penerima baru ke buku kontak")
    public ApiResponse<SaveRecipientDataDto> saveRecipient(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody SaveRecipientRequest request
    ) {
        return ApiResponse.success(transfersService.saveRecipient(principal.userId(), request));
    }

    @DeleteMapping("/recipients/{recipientId}")
    @Operation(summary = "Soft delete penerima dari daftar tersimpan")
    public ApiResponse<Void> deleteRecipient(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String recipientId
    ) {
        transfersService.deleteRecipient(principal.userId(), recipientId);
        return ApiResponse.success(null);
    }

    @PostMapping("/inquiry")
    @Operation(summary = "Inquiry rekening atau proxy BI-Fast dan buat single-use draft 5 menit")
    public ApiResponse<TransferInquiryDataDto> inquiry(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody TransferInquiryRequest request
    ) {
        return ApiResponse.success(transfersService.inquiryTransfer(principal.userId(), request));
    }

    @PostMapping("/execute")
    @Operation(summary = "Eksekusi transfer atomik dengan Idempotency-Key, PIN HITL, & SELECT FOR UPDATE")
    public ApiResponse<TransferReceiptDataDto> execute(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransferExecuteRequest request,
            HttpServletRequest httpRequest
    ) {
        String ip = httpRequest.getRemoteAddr();
        return ApiResponse.success(transfersService.executeTransfer(principal.userId(), idempotencyKey, request, principal.sessionId(), ip));
    }
}
