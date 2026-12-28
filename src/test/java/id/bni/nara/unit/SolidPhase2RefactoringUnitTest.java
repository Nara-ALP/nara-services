package id.bni.nara.unit;

import id.bni.nara.common.config.RateLimitFilter;
import id.bni.nara.common.config.RateLimitProperties;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.constants.AdminAnalyticsPeriodEnum;
import id.bni.nara.module.admin.model.constants.AdminAuditEventSummaryEnum;
import id.bni.nara.module.admin.model.dto.request.UpdateUserStatusRequest;
import id.bni.nara.module.admin.repository.AdminSecurityAuditRepository;
import id.bni.nara.module.admin.service.AdminSecurityAuditService;
import id.bni.nara.module.admin.service.AdminUserManagementService;
import id.bni.nara.module.assistant.ai.AiProviderRouter;
import id.bni.nara.module.assistant.model.constants.AssistantIntentTypeEnum;
import id.bni.nara.module.assistant.model.dto.internal.IntentDispatchContext;
import id.bni.nara.module.assistant.model.dto.internal.ResolvedChatIntent;
import id.bni.nara.module.assistant.model.dto.request.AssistantChatRequest;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.service.AssistantEwalletTopupDraftService;
import id.bni.nara.module.assistant.service.AssistantEwalletTopupService;
import id.bni.nara.module.assistant.service.AssistantIntentLogService;
import id.bni.nara.module.assistant.service.AssistantIntentResolver;
import id.bni.nara.module.assistant.service.AssistantService;
import id.bni.nara.module.assistant.service.TransferFollowUpService;
import id.bni.nara.module.assistant.service.handler.AssistantIntentHandler;
import id.bni.nara.module.auth.model.entity.AppUser;
import id.bni.nara.module.auth.repository.AppUserRepository;
import id.bni.nara.module.auth.repository.AuthSessionRepository;
import id.bni.nara.module.auth.repository.UserCredentialRepository;
import id.bni.nara.module.auth.service.SecurityEventService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SolidPhase2RefactoringUnitTest {

    @Mock
    private AdminSecurityAuditRepository securityAuditRepository;
    @Mock
    private AppUserRepository appUserRepository;
    @Mock
    private UserCredentialRepository userCredentialRepository;
    @Mock
    private AuthSessionRepository authSessionRepository;
    @Mock
    private SecurityEventService securityEventService;

    @Test
    void rateLimitFilterHonorsExternalizedRateLimitPropertiesWithoutCodeChanges() throws Exception {
        RateLimitProperties customProps = new RateLimitProperties(
                Map.of("/api/v1/custom/endpoint", 2),
                100
        );
        RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), customProps);
        FilterChain chain = mock(FilterChain.class);

        int lastStatus = 200;
        for (int i = 0; i < 3; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/custom/endpoint");
            req.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            lastStatus = res.getStatus();
        }
        assertThat(lastStatus).isEqualTo(429);
        assertThat(customProps.limitForPath("/api/v1/assistant/chat")).isEqualTo(30);
    }

    @Test
    void splitAdminSecurityAuditAndUserManagementServicesPreserveBehavior() {
        AdminSecurityAuditService auditService = new AdminSecurityAuditService(securityAuditRepository, new ObjectMapper());
        when(securityAuditRepository.findSecurityEvents(anyString(), any(), eq(false), eq(0L), eq(10)))
                .thenReturn(List.of(new AdminSecurityAuditRepository.SecurityEventRow(
                        1L, "usr_01", "LOGIN_SUCCESS", "127.0.0.1", "{\"ok\":true}", WibTimeUtil.nowWib(), "Budi"
                )));

        var events = auditService.getSecurityEvents("LOGIN_SUCCESS", "usr_01", 10);
        assertThat(events).hasSize(1);
        assertThat(events.get(0).summary()).isEqualTo(AdminAuditEventSummaryEnum.LOGIN_SUCCESS.getSummary());
        assertThat(AdminAnalyticsPeriodEnum.parse("today")).isEqualTo(AdminAnalyticsPeriodEnum.TODAY);

        AdminUserManagementService userMgmt = new AdminUserManagementService(
                appUserRepository, userCredentialRepository, authSessionRepository, securityEventService
        );
        AppUser customer = new AppUser();
        customer.setId("usr_02");
        customer.setRole("CUSTOMER");
        customer.setStatus("ACTIVE");
        when(appUserRepository.findById("usr_02")).thenReturn(Optional.of(customer));

        var result = userMgmt.updateUserStatus("adm_01", "usr_02",
                new UpdateUserStatusRequest("LOCKED", false, null, null, "audit test"));
        assertThat(result.status()).isEqualTo("LOCKED");
        verify(authSessionRepository).revokeAllActiveByUserId(eq("usr_02"), any());
        verify(securityEventService).recordSecurityEvent(eq("usr_02"), eq("ADMIN_STATUS_UPDATED"), any());
    }

    @Test
    void assistantServiceDispatchesPluggableCustomHandlerStrategy() {
        AssistantIntentResolver resolver = mock(AssistantIntentResolver.class);
        TransferFollowUpService followUp = mock(TransferFollowUpService.class);
        AssistantEwalletTopupDraftService topupDraft = mock(AssistantEwalletTopupDraftService.class);
        AssistantEwalletTopupService topupExec = mock(AssistantEwalletTopupService.class);
        AssistantIntentLogService intentLog = mock(AssistantIntentLogService.class);
        AiProviderRouter router = mock(AiProviderRouter.class);

        AssistantIntentHandler customRecurringHandler = new AssistantIntentHandler() {
            @Override
            public Set<ParsedAction> supportedActions() {
                return Set.of(ParsedAction.RECURRING);
            }

            @Override
            public AssistantChatResponse handle(IntentDispatchContext context) {
                return AssistantChatResponse.textOnly(
                        context.intentId(), AssistantIntentTypeEnum.GENERAL_HELP, "CUSTOM_STRATEGY_OK"
                );
            }
        };

        AssistantService service = new AssistantService(
                resolver, followUp, topupDraft, topupExec, intentLog,
                TransactionOperations.withoutTransaction(), router, List.of(customRecurringHandler)
        );

        AssistantChatRequest req = new AssistantChatRequest("ses_1", "jadwalkan rutin", null, null, null);
        ResolvedChatIntent resolved = new ResolvedChatIntent(
                "usr_01", req, req, "jadwalkan rutin", "TIER_0_GATEWAY", "TIER_0",
                ParsedAction.RECURRING, null, null, null, null, null,
                false, null, null, null, null
        );
        when(resolver.resolve("usr_01", req)).thenReturn(resolved);

        AssistantChatResponse resp = service.chat("usr_01", req, "TEXT");
        assertThat(resp.replyText()).isEqualTo("CUSTOM_STRATEGY_OK");
    }
}
