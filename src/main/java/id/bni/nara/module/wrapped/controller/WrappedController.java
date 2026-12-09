package id.bni.nara.module.wrapped.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.wrapped.model.dto.response.WondrWrappedDataDto;
import id.bni.nara.module.wrapped.service.WrappedService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assistant/wrapped")
@Tag(name = "wondr Wrapped (MVP-05)", description = "Kilas finansial 6-slide deterministik bulanan")
public class WrappedController {

    private final WrappedService wrappedService;

    public WrappedController(WrappedService wrappedService) {
        this.wrappedService = wrappedService;
    }

    @GetMapping
    @Operation(summary = "Ambil ringkasan 6-slide wondr Wrapped deterministik untuk suatu periode")
    public ApiResponse<WondrWrappedDataDto> getWrapped(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) String period
    ) {
        return ApiResponse.success(wrappedService.getWrapped(principal.userId(), period));
    }
}
