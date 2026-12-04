package id.bni.nara.integration;

import id.bni.nara.common.constants.ErrorCodeEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthAndRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetLockState() {
        jdbcTemplate.update("UPDATE USER_CREDENTIALS SET pin_failed_count = 0, pin_locked_until = NULL WHERE user_id IN ('usr_01', 'usr_admin_01')");
        jdbcTemplate.update("UPDATE USERS SET status = 'ACTIVE' WHERE id IN ('usr_01', 'usr_admin_01')");
    }

    @Test
    void loginRefreshRotationLogoutAndRbacAndSwaggerWorkEndToEnd() throws Exception {
        // 1. Login as CUSTOMER
        MvcResult custRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nara.demo@example.com","pin":"123456","deviceId":"dev-it-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.user.role").value("CUSTOMER"))
                .andReturn();

        JsonNode custJson = objectMapper.readTree(custRes.getResponse().getContentAsString());
        String custAccess = custJson.path("data").path("accessToken").asString();
        String custRefresh = custJson.path("data").path("refreshToken").asString();

        // 2. RBAC: CUSTOMER accessing /api/v1/admin/** must get 403 FORBIDDEN
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + custAccess))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.errorCode").value(ErrorCodeEnum.FORBIDDEN.getCode()));

        // 3. Refresh token rotation: refresh works once, reuse of old refresh fails
        MvcResult refRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + custRefresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode refJson = objectMapper.readTree(refRes.getResponse().getContentAsString());
        String rotatedAccess = refJson.path("data").path("accessToken").asString();
        String rotatedRefresh = refJson.path("data").path("refreshToken").asString();
        assertThat(rotatedRefresh).isNotEqualTo(custRefresh);

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + custRefresh + "\"}"))
                .andExpect(status().isUnauthorized());

        // Replay detection revoked all active sessions; both old & rotated access tokens are rejected immediately
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + custAccess))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + rotatedAccess))
                .andExpect(status().isUnauthorized());

        // 4. Fresh login + logout succeeds, and logged-out access token is rejected immediately
        MvcResult freshCustRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nara.demo@example.com","pin":"123456","deviceId":"dev-it-01"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String freshAccess = objectMapper.readTree(freshCustRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asString();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + freshAccess))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + freshAccess))
                .andExpect(status().isUnauthorized());

        // 5. Login as ADMIN & verify /admin/** succeeds (200 OK)
        MvcResult adminRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin.bni@example.com","pin":"654321","deviceId":"dev-admin-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"))
                .andReturn();
        String adminAccess = objectMapper.readTree(adminRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asString();

        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + adminAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUsers").isNumber());

        mockMvc.perform(get("/api/v1/admin/audit/security-events")
                        .header("Authorization", "Bearer " + adminAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        // 6. Swagger OpenAPI v3 spec is reachable and includes core endpoints
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/api/v1/transfers/execute")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/api/v1/admin/analytics/overview")));
    }

    @Test
    void locksPinAfter3InvalidAttemptsAndAllowsAdminUnlockAndBiometricEnroll() throws Exception {
        for (int i = 1; i <= 2; i++) {
            int expectedRemaining = 3 - i;
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"nara.demo@example.com","pin":"000000","deviceId":"dev-it-02"}
                                    """))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.errorCode").value(ErrorCodeEnum.INVALID_PIN.getCode()))
                    .andExpect(jsonPath("$.error.details.remainingAttempts").value(expectedRemaining));
        }

        // 3rd wrong attempt triggers 423 PIN_LOCKED
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nara.demo@example.com","pin":"000000","deviceId":"dev-it-02"}
                                """))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.error.errorCode").value(ErrorCodeEnum.PIN_LOCKED.getCode()))
                .andExpect(jsonPath("$.error.details.lockedUntil").isNotEmpty());

        // Even valid PIN is blocked while locked
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nara.demo@example.com","pin":"123456","deviceId":"dev-it-02"}
                                """))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.error.errorCode").value(ErrorCodeEnum.PIN_LOCKED.getCode()));

        // Admin logs in and unlocks user PIN
        MvcResult adminRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin.bni@example.com","pin":"654321","deviceId":"dev-admin-01"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String adminAccess = objectMapper.readTree(adminRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asString();

        mockMvc.perform(patch("/api/v1/admin/users/usr_01/status")
                        .header("Authorization", "Bearer " + adminAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"unlockPin\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pinUnlocked").value(true));

        // Customer login works again + biometric enrollment + cryptographic biometric login
        MvcResult custRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nara.demo@example.com","pin":"123456","deviceId":"wondr-rn-device-001"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String custAccess = objectMapper.readTree(custRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asString();

        mockMvc.perform(post("/api/v1/auth/biometric/enroll")
                        .header("Authorization", "Bearer " + custAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deviceId":"wondr-rn-device-001","biometricToken":"signed-secure-bio-token-001"}
                                """))
                .andExpect(status().isOk());

        // Dummy boolean rejected
        mockMvc.perform(post("/api/v1/auth/biometric")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deviceId":"wondr-rn-device-001","biometricToken":"true"}
                                """))
                .andExpect(status().isUnauthorized());

        // Registered cryptographic token succeeds
        mockMvc.perform(post("/api/v1/auth/biometric")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deviceId":"wondr-rn-device-001","biometricToken":"signed-secure-bio-token-001"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.id").value("usr_01"));
    }
}
