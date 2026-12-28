package id.bni.nara.module.transfers.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.common.util.ClientIpResolver;
import id.bni.nara.module.transfers.model.dto.request.SaveRecipientRequest;
import id.bni.nara.module.transfers.model.dto.request.TransferExecuteRequest;
import id.bni.nara.module.transfers.model.dto.request.TransferInquiryRequest;
import id.bni.nara.module.transfers.model.dto.response.BankItemDto;
import id.bni.nara.module.transfers.model.dto.response.RecipientsListDataDto;
import id.bni.nara.module.transfers.model.dto.response.SaveRecipientDataDto;
import id.bni.nara.module.transfers.model.dto.response.TransferInquiryDataDto;
import id.bni.nara.module.transfers.model.dto.response.TransferReceiptDataDto;
import id.bni.nara.module.transfers.service.TransferRecipientService;
import id.bni.nara.module.transfers.service.TransfersService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/transfers")
@RequiredArgsConstructor
@Tag(name = "Transfers & Recipients", description = "CRUD Penerima, Daftar Bank, Inquiry Draft 5m, & Eksekusi Atomik HITL")
public class TransfersController {

    private final TransfersService transfersService;
    private final TransferRecipientService transferRecipientService;

    @GetMapping("/banks")
    @Operation(summary = "Daftar bank tujuan yang didukung")
    public ApiResponse<List<BankItemDto>> getSupportedBanks() {
        return ApiResponse.success(transfersService.getSupportedBanks());
    }

    @GetMapping("/recipients")
    @Operation(summary = "Daftar penerima (tab saved atau recent) dengan pencarian")
    public ApiResponse<RecipientsListDataDto> getTransferRecipients(
            @AuthenticationPrincipal AuthPrincipal authenticatedUser,
            @RequestParam(name = "tab", required = false) String recipientTab,
            @RequestParam(name = "q", required = false) String searchQuery
    ) {
        return ApiResponse.success(
                transferRecipientService.getRecipients(authenticatedUser.userId(), recipientTab, searchQuery));
    }

    @PostMapping("/recipients")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Simpan penerima baru ke buku kontak")
    public ApiResponse<SaveRecipientDataDto> saveTransferRecipient(
            @AuthenticationPrincipal AuthPrincipal authenticatedUser,
            @Valid @RequestBody SaveRecipientRequest saveRecipientRequest
    ) {
        return ApiResponse.success(
                transferRecipientService.saveRecipient(authenticatedUser.userId(), saveRecipientRequest));
    }

    @DeleteMapping("/recipients/{recipientId}")
    @Operation(summary = "Soft delete penerima dari daftar tersimpan")
    public ApiResponse<Void> deleteTransferRecipient(
            @AuthenticationPrincipal AuthPrincipal authenticatedUser,
            @PathVariable String recipientId
    ) {
        transferRecipientService.deleteRecipient(authenticatedUser.userId(), recipientId);
        return ApiResponse.success(null);
    }

    @PostMapping("/inquiry")
    @Operation(summary = "Inquiry rekening atau proxy BI-Fast dan buat single-use draft 5 menit")
    public ApiResponse<TransferInquiryDataDto> inquireTransferDestination(
            @AuthenticationPrincipal AuthPrincipal authenticatedUser,
            @Valid @RequestBody TransferInquiryRequest inquiryRequest
    ) {
        return ApiResponse.success(
                transfersService.inquiryTransfer(authenticatedUser.userId(), inquiryRequest));
    }

    @PostMapping("/execute")
    @Operation(summary = "Eksekusi transfer atomik dengan Idempotency-Key, PIN HITL, & SELECT FOR UPDATE")
    public ApiResponse<TransferReceiptDataDto> executeTransfer(
            @AuthenticationPrincipal AuthPrincipal authenticatedUser,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransferExecuteRequest executeRequest,
            HttpServletRequest httpServletRequest
    ) {
        String clientIpAddress = ClientIpResolver.resolve(httpServletRequest);
        return ApiResponse.success(transfersService.executeTransfer(
                authenticatedUser.userId(),
                idempotencyKey,
                executeRequest,
                authenticatedUser.sessionId(),
                clientIpAddress
        ));
    }
}
