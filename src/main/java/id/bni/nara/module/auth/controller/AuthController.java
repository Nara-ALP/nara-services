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
    @Operation(summary = "Login dengan kredensial dan PIN 6-digit")
    public ApiResponse<AuthSessionData> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        return ApiResponse.success(authService.login(request, clientIp(httpRequest)));
    }

    @PostMapping("/biometric")
    @Operation(summary = "Login biometrik dengan device-bound biometricToken")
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
    @Operation(summary = "Rotasi refresh token dan terbitkan access token baru")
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
