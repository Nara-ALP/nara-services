package id.bni.nara.unit;

import id.bni.nara.common.config.SecurityProperties;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.security.JwtAuthenticationFilter;
import id.bni.nara.common.security.JwtService;
import id.bni.nara.common.util.CryptoHashUtil;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.auth.model.constants.UserRoleEnum;
import id.bni.nara.module.auth.model.constants.UserStatusEnum;
import id.bni.nara.module.auth.model.dto.request.BiometricLoginRequest;
import id.bni.nara.module.auth.model.dto.request.LoginRequest;
import id.bni.nara.module.auth.model.dto.request.RefreshTokenRequest;
import id.bni.nara.module.auth.model.entity.AppUser;
import id.bni.nara.module.auth.model.entity.AuthSession;
import id.bni.nara.module.auth.model.entity.UserCredential;
import id.bni.nara.module.auth.repository.AppUserRepository;
import id.bni.nara.module.auth.repository.AuthSessionRepository;
import id.bni.nara.module.auth.repository.SecurityEventRepository;
import id.bni.nara.module.auth.repository.UserCredentialRepository;
import id.bni.nara.module.auth.service.AuthService;
import id.bni.nara.module.auth.service.AuthSessionValidationAdapter;
import id.bni.nara.module.auth.service.PinVerificationService;
import id.bni.nara.module.auth.service.SecurityEventService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthSecurityHardeningUnitTest {

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private UserCredentialRepository userCredentialRepository;

    @Mock
    private AuthSessionRepository authSessionRepository;

    @Mock
    private PinVerificationService pinVerificationService;

    @Mock
    private SecurityEventService securityEventService;

    private SecurityProperties securityProperties;
    private JwtService jwtService;
    private ObjectMapper objectMapper;
    private JwtAuthenticationFilter jwtAuthenticationFilter;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        securityProperties = new SecurityProperties("super-secret-jwt-key-minimum-32-chars", 900, 7, "");
        jwtService = new JwtService(securityProperties);
        objectMapper = new ObjectMapper();
        jwtAuthenticationFilter = new JwtAuthenticationFilter(
                jwtService,
                new AuthSessionValidationAdapter(authSessionRepository, appUserRepository),
                objectMapper
        );
        authService = new AuthService(
                appUserRepository,
                userCredentialRepository,
                authSessionRepository,
                pinVerificationService,
                securityEventService,
                jwtService,
                securityProperties
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtFilterAllowsActiveSessionAndActiveUser() throws Exception {
        String token = jwtService.issueAccessToken("usr_01", "nara.demo@example.com", "CUSTOMER", "ses_01");
        AuthSession session = activeSession("ses_01", "usr_01");
        AppUser user = activeUser("usr_01");

        when(authSessionRepository.findById("ses_01")).thenReturn(Optional.of(session));
        when(appUserRepository.findById("usr_01")).thenReturn(Optional.of(user));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/test");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        jwtAuthenticationFilter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void jwtFilterRejectsRevokedSession() throws Exception {
        String token = jwtService.issueAccessToken("usr_01", "nara.demo@example.com", "CUSTOMER", "ses_01");
        AuthSession revoked = activeSession("ses_01", "usr_01");
        revoked.setRevokedAt(WibTimeUtil.nowWib().minusMinutes(1));

        when(authSessionRepository.findById("ses_01")).thenReturn(Optional.of(revoked));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/logout");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        jwtAuthenticationFilter.doFilter(request, response, filterChain);

        verify(filterChain, never()).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains(ErrorCodeEnum.SESSION_INVALID.getCode());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void jwtFilterRejectsExpiredSession() throws Exception {
        String token = jwtService.issueAccessToken("usr_01", "nara.demo@example.com", "CUSTOMER", "ses_01");
        AuthSession expired = activeSession("ses_01", "usr_01");
        expired.setExpiresAt(WibTimeUtil.nowWib().minusSeconds(10));

        when(authSessionRepository.findById("ses_01")).thenReturn(Optional.of(expired));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/logout");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        jwtAuthenticationFilter.doFilter(request, response, filterChain);

        verify(filterChain, never()).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains(ErrorCodeEnum.SESSION_INVALID.getCode());
    }

    @Test
    void jwtFilterRejectsLockedOrClosedUser() throws Exception {
        String token = jwtService.issueAccessToken("usr_01", "nara.demo@example.com", "CUSTOMER", "ses_01");
        AuthSession session = activeSession("ses_01", "usr_01");
        AppUser lockedUser = activeUser("usr_01");
        lockedUser.setStatus(UserStatusEnum.LOCKED.name());

        when(authSessionRepository.findById("ses_01")).thenReturn(Optional.of(session));
        when(appUserRepository.findById("usr_01")).thenReturn(Optional.of(lockedUser));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/logout");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        jwtAuthenticationFilter.doFilter(request, response, filterChain);

        verify(filterChain, never()).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains(ErrorCodeEnum.ACCOUNT_INACTIVE.getCode());
    }

    @Test
    void refreshUsesRowLockAndRejectsInactiveUserWithoutRotating() {
        String rawRefresh = "raw-refresh-token-value";
        String hash = CryptoHashUtil.sha256Hex(rawRefresh);
        AuthSession session = activeSession("ses_01", "usr_01");
        session.setRefreshTokenHash(hash);

        AppUser closedUser = activeUser("usr_01");
        closedUser.setStatus(UserStatusEnum.CLOSED.name());

        when(authSessionRepository.findByRefreshTokenHashForUpdate(hash)).thenReturn(Optional.of(session));
        when(appUserRepository.findById("usr_01")).thenReturn(Optional.of(closedUser));

        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest(rawRefresh), "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCodeEnum.ACCOUNT_INACTIVE);

        verify(authSessionRepository).findByRefreshTokenHashForUpdate(hash);
        verify(authSessionRepository, never()).save(any());
        assertThat(session.getRevokedAt()).isNull();
    }

    @Test
    void biometricLoginQueriesByHashAndRejectsWhenPinIsLocked() {
        String deviceId = "dev-01";
        String bioToken = "signed-secure-bio-token-001";
        String candidateHash = CryptoHashUtil.sha256Hex(deviceId + ":" + bioToken);

        UserCredential credential = new UserCredential();
        credential.setUserId("usr_01");
        credential.setBiometricTokenHash(candidateHash);
        credential.setPinLockedUntil(WibTimeUtil.nowWib().plusMinutes(10));

        when(userCredentialRepository.findByBiometricTokenHash(candidateHash)).thenReturn(Optional.of(credential));

        assertThatThrownBy(() -> authService.biometricLogin(new BiometricLoginRequest(deviceId, bioToken), "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCodeEnum.PIN_LOCKED);
                    assertThat(be.getDetails()).containsKey("lockedUntil");
                });

        verify(userCredentialRepository, never()).findAll();
        verify(userCredentialRepository).findByBiometricTokenHash(candidateHash);
    }

    @Test
    void loginReturnsGenericInvalidCredentialsForLockedOrClosedAccount() {
        AppUser lockedUser = activeUser("usr_01");
        lockedUser.setStatus(UserStatusEnum.LOCKED.name());
        when(appUserRepository.findByEmailIgnoreCase("nara.demo@example.com"))
                .thenReturn(Optional.of(lockedUser));

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("nara.demo@example.com", "123456", "dev-01"), "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCodeEnum.INVALID_CREDENTIALS);

        verify(pinVerificationService, never()).verifyPinOrThrow(any(), any(), any(), any(), any(), eq(true));
    }

    @Test
    void securityEventServiceSerializesQuotesAndBackslashesIntoValidJson() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        SecurityEventService realService = new SecurityEventService(new SecurityEventRepository(jdbcTemplate), objectMapper);
        String trickyDeviceId = "dev-\"quoted\"\\slash";

        realService.recordSecurityEvent("usr_01", null, null, "LOGIN_BIOMETRIC", "127.0.0.1", Map.of("deviceId", trickyDeviceId));

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).update(
                anyString(),
                eq("usr_01"),
                eq(null),
                eq(null),
                eq("LOGIN_BIOMETRIC"),
                eq("127.0.0.1"),
                jsonCaptor.capture()
        );

        JsonNode parsed = objectMapper.readTree(jsonCaptor.getValue());
        assertThat(parsed.path("deviceId").asString()).isEqualTo(trickyDeviceId);
    }

    private AuthSession activeSession(String sessionId, String userId) {
        OffsetDateTime now = WibTimeUtil.nowWib();
        AuthSession session = new AuthSession();
        session.setId(sessionId);
        session.setUserId(userId);
        session.setDeviceId("dev-01");
        session.setRefreshTokenHash("hash");
        session.setCreatedAt(now.minusMinutes(5));
        session.setExpiresAt(now.plusDays(7));
        return session;
    }

    private AppUser activeUser(String userId) {
        AppUser user = new AppUser();
        user.setId(userId);
        user.setCifNumber("CIF10000001");
        user.setEmail("nara.demo@example.com");
        user.setFullName("Nara Pratama");
        user.setRole(UserRoleEnum.CUSTOMER.name());
        user.setStatus(UserStatusEnum.ACTIVE.name());
        return user;
    }
}
