package id.bni.nara.module.auth.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.auth.model.dto.request.BiometricEnrollRequest;
import id.bni.nara.module.auth.model.dto.request.BiometricLoginRequest;
import id.bni.nara.module.auth.model.dto.request.LoginRequest;
import id.bni.nara.module.auth.model.dto.request.RefreshTokenRequest;
import id.bni.nara.module.auth.model.dto.response.AuthSessionData;
import id.bni.nara.module.auth.model.dto.response.RefreshTokenData;
import id.bni.nara.module.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Login PIN/Biometrik, Refresh Token Rotation, & Logout")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Login dengan email dan PIN 6-digit")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Login successful"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid credentials or PIN (NARA-4010 / NARA-4003)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "423", description = "PIN locked after 3 failed attempts (NARA-4008)")
    })
    public ApiResponse<AuthSessionData> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        return ApiResponse.success(authService.login(request, clientIp(httpRequest)));
    }

    @PostMapping("/biometric")
    @SecurityRequirements
    @Operation(summary = "Login biometrik dengan device-bound biometricToken")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Biometric login successful"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid or unenrolled biometric token (NARA-4012 / NARA-4013)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "423", description = "PIN locked (NARA-4008)")
    })
    public ApiResponse<AuthSessionData> biometricLogin(
            @Valid @RequestBody BiometricLoginRequest request,
            HttpServletRequest httpRequest
    ) {
        return ApiResponse.success(authService.biometricLogin(request, clientIp(httpRequest)));
    }

    @PostMapping("/biometric/enroll")
    @Operation(summary = "Daftarkan device-bound biometricToken untuk sesi aktif")
    public ApiResponse<Void> enrollBiometric(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody BiometricEnrollRequest request,
            HttpServletRequest httpRequest
    ) {
        authService.enrollBiometric(principal.userId(), request, clientIp(httpRequest));
        return ApiResponse.success(null);
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(summary = "Rotasi refresh token dan terbitkan access token baru")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Token rotated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid, expired, or replayed refresh token (NARA-4016 / NARA-4017 / NARA-4018)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Account inactive or locked (NARA-4011)")
    })
    public ApiResponse<RefreshTokenData> refresh(
            @Valid @RequestBody RefreshTokenRequest request,
            HttpServletRequest httpRequest
    ) {
        return ApiResponse.success(authService.refresh(request, clientIp(httpRequest)));
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout dan cabut sesi aktif")
    public ApiResponse<Void> logout(
            @AuthenticationPrincipal AuthPrincipal principal,
            HttpServletRequest httpRequest
    ) {
        authService.logout(principal, clientIp(httpRequest));
        return ApiResponse.success(null);
    }

    private String clientIp(HttpServletRequest req) {
        String forwarded = req.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }
}
