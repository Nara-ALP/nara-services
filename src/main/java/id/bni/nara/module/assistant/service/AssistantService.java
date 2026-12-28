package id.bni.nara.module.assistant.service;

import id.bni.nara.common.util.CryptoHashUtil;
import id.bni.nara.module.assistant.ai.AiProviderRouter;
import id.bni.nara.module.assistant.model.constants.AssistantChannelEnum;
import id.bni.nara.module.assistant.model.constants.AssistantErrorDetailKeyEnum;
import id.bni.nara.module.assistant.model.constants.AssistantErrorEnum;
import id.bni.nara.module.assistant.model.constants.AssistantIdPrefixEnum;
import id.bni.nara.module.assistant.model.constants.AssistantIntentTypeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantReplyMessageEnum;
import id.bni.nara.module.assistant.model.constants.AssistantRoutingTierEnum;
import id.bni.nara.module.assistant.model.constants.PromptGuardrailRejectionReasonEnum;
import id.bni.nara.module.assistant.model.dto.internal.IntentDispatchContext;
import id.bni.nara.module.assistant.model.dto.internal.ResolvedChatIntent;
import id.bni.nara.module.assistant.model.dto.request.AssistantChatRequest;
import id.bni.nara.module.assistant.model.dto.request.AssistantTopupBillExecuteRequest;
import id.bni.nara.module.assistant.model.dto.request.AssistantTopupBillInquiryRequest;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.model.dto.response.AssistantPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantVoiceResponse;
import id.bni.nara.module.assistant.model.dto.response.AssistantVoiceTranscribeResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.service.handler.AssistantIntentHandler;
import id.bni.nara.module.assistant.service.handler.MutationQueryIntentHandler;
import id.bni.nara.module.assistant.service.handler.QuestProgressIntentHandler;
import id.bni.nara.module.assistant.service.handler.SpendingAnomalyIntentHandler;
import id.bni.nara.module.assistant.service.handler.SplitBillIntentHandler;
import id.bni.nara.module.assistant.service.handler.StaticHelpIntentHandler;
import id.bni.nara.module.assistant.service.handler.TopupEwalletIntentHandler;
import id.bni.nara.module.assistant.service.handler.TransferIntentHandler;
import id.bni.nara.module.assistant.support.AssistantFinancialCalculator;
import id.bni.nara.module.transfers.model.dto.response.TransferReceiptDataDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

@Service
public class AssistantService {

    private final AssistantIntentResolver assistantIntentResolver;
    private final TransferFollowUpService transferFollowUpService;
    private final AssistantEwalletTopupDraftService assistantEwalletTopupDraftService;
    private final AssistantEwalletTopupService assistantEwalletTopupService;
    private final AssistantIntentLogService assistantIntentLogService;
    private final TransactionOperations transactionOperations;
    private final AiProviderRouter aiProviderRouter;
    private final Map<ParsedAction, AssistantIntentHandler> intentHandlers;
    private final AssistantIntentHandler fallbackHandler;

    @Autowired
    public AssistantService(
            AssistantIntentResolver assistantIntentResolver,
            TransferFollowUpService transferFollowUpService,
            AssistantEwalletTopupDraftService assistantEwalletTopupDraftService,
            AssistantEwalletTopupService assistantEwalletTopupService,
            AssistantIntentLogService assistantIntentLogService,
            TransactionOperations transactionOperations,
            AiProviderRouter aiProviderRouter,
            List<AssistantIntentHandler> handlers
    ) {
        this.assistantIntentResolver = assistantIntentResolver;
        this.transferFollowUpService = transferFollowUpService;
        this.assistantEwalletTopupDraftService = assistantEwalletTopupDraftService;
        this.assistantEwalletTopupService = assistantEwalletTopupService;
        this.assistantIntentLogService = assistantIntentLogService;
        this.transactionOperations = transactionOperations;
        this.aiProviderRouter = aiProviderRouter;

        EnumMap<ParsedAction, AssistantIntentHandler> registry = new EnumMap<>(ParsedAction.class);
        if (handlers != null) {
            for (AssistantIntentHandler handler : handlers) {
                for (ParsedAction action : handler.supportedActions()) {
                    registry.put(action, handler);
                }
            }
        }
        this.intentHandlers = Map.copyOf(registry);
        this.fallbackHandler = this.intentHandlers.getOrDefault(ParsedAction.UNKNOWN, new StaticHelpIntentHandler());
    }

    public AssistantService(
            AssistantIntentResolver assistantIntentResolver,
            TransferFollowUpService transferFollowUpService,
            AssistantTransferService assistantTransferService,
            AssistantEwalletTopupDraftService assistantEwalletTopupDraftService,
            AssistantEwalletTopupService assistantEwalletTopupService,
            AssistantAnalyticsService assistantAnalyticsService,
            AssistantIntentLogService assistantIntentLogService,
            TransactionOperations transactionOperations,
            AiProviderRouter aiProviderRouter,
            AssistantFinancialCalculator assistantFinancialCalculator
    ) {
        this(
                assistantIntentResolver,
                transferFollowUpService,
                assistantEwalletTopupDraftService,
                assistantEwalletTopupService,
                assistantIntentLogService,
                transactionOperations,
                aiProviderRouter,
                List.of(
                        new TransferIntentHandler(assistantTransferService),
                        new TopupEwalletIntentHandler(assistantEwalletTopupDraftService),
                        new MutationQueryIntentHandler(assistantAnalyticsService),
                        new SpendingAnomalyIntentHandler(assistantAnalyticsService),
                        new QuestProgressIntentHandler(assistantAnalyticsService),
                        new SplitBillIntentHandler(assistantFinancialCalculator),
                        new StaticHelpIntentHandler()
                )
        );
    }

    public AssistantService(
            AssistantIntentResolver assistantIntentResolver,
            TransferFollowUpService transferFollowUpService,
            AssistantTransferService assistantTransferService,
            AssistantEwalletTopupDraftService assistantEwalletTopupDraftService,
            AssistantEwalletTopupService assistantEwalletTopupService,
            AssistantAnalyticsService assistantAnalyticsService,
            AssistantIntentLogService assistantIntentLogService,
            TransactionOperations transactionOperations,
            AiProviderRouter aiProviderRouter
    ) {
        this(
                assistantIntentResolver,
                transferFollowUpService,
                assistantTransferService,
                assistantEwalletTopupDraftService,
                assistantEwalletTopupService,
                assistantAnalyticsService,
                assistantIntentLogService,
                transactionOperations,
                aiProviderRouter,
                new AssistantFinancialCalculator(new Tier0IndonesianParser())
        );
    }

    /**
     * Resolves NLU intent outside any DB transaction so local/cloud AI calls never hold Hikari
     * connections, then opens a short transaction solely for draft writes and intent audit logging.
     */
    public AssistantChatResponse chat(String userId, AssistantChatRequest req, String inputChannel) {
        long startNs = System.nanoTime();
        ResolvedChatIntent resolved = assistantIntentResolver.resolve(userId, req);
        String intentId = generateIntentId();
        return transactionOperations.execute(
                status -> executeResolvedIntent(userId, req, inputChannel, startNs, resolved, intentId)
        );
    }

    private AssistantChatResponse executeResolvedIntent(
            String userId,
            AssistantChatRequest req,
            String inputChannel,
            long startNs,
            ResolvedChatIntent resolved,
            String intentId
    ) {
        AtomicBoolean intentAlreadyLogged = new AtomicBoolean(false);
        BiConsumer<String, AssistantPayload> persistIntentNow = (outcome, payload) -> {
            if (intentAlreadyLogged.compareAndSet(false, true)) {
                recordIntentLog(resolved, intentId, inputChannel, startNs, outcome, payload);
            }
        };

        AssistantChatResponse response = dispatchIntent(resolved, intentId, persistIntentNow);

        if (intentAlreadyLogged.compareAndSet(false, true)) {
            recordIntentLog(resolved, intentId, inputChannel, startNs, resolved.resolveOutcome(response), response.payload());
        }

        if (response.isIntentType(AssistantIntentTypeEnum.TRANSFER_INTENT)) {
            transferFollowUpService.cancelOtherSessionDrafts(userId, req.sessionId(), intentId);
        }

        return response;
    }

    // No @Transactional: STT and LLM calls must not hold a DB connection (FR-AST-05); chat() opens its own.
    public AssistantVoiceTranscribeResponse transcribeVoice(
            byte[] audioBytes,
            String filename,
            String contentType,
            Integer durationSec
    ) {
        if (audioBytes == null || audioBytes.length == 0) {
            throw AssistantErrorEnum.AUDIO_FILE_EMPTY.toException(
                    Map.of(AssistantErrorDetailKeyEnum.REASON.getKey(), "EMPTY_TRANSCRIPT"));
        }
        String transcript = aiProviderRouter.transcribeAudio(audioBytes, filename, contentType);
        if (transcript == null || transcript.isBlank()) {
            throw AssistantErrorEnum.EMPTY_TRANSCRIPT.toException(
                    Map.of(AssistantErrorDetailKeyEnum.REASON.getKey(), "EMPTY_TRANSCRIPT"));
        }
        return new AssistantVoiceTranscribeResponse(transcript.trim(), durationSec);
    }

    public AssistantVoiceResponse processVoiceOneStep(
            String userId,
            String sessionId,
            byte[] audioBytes,
            String filename,
            String contentType,
            Integer durationSec,
            String preferredSourceAccountId
    ) {
        AssistantVoiceTranscribeResponse transcribed = transcribeVoice(audioBytes, filename, contentType, durationSec);
        AssistantChatResponse chatResponse = chat(
                userId,
                new AssistantChatRequest(sessionId, transcribed.transcript(), preferredSourceAccountId, null, null),
                AssistantChannelEnum.VOICE.name()
        );
        return new AssistantVoiceResponse(transcribed.transcript(), chatResponse);
    }

    @Transactional
    public TransferReceiptDataDto executeTopupBill(
            String userId,
            String idempotencyKey,
            AssistantTopupBillExecuteRequest req,
            String sessionId,
            String ipAddress
    ) {
        return assistantEwalletTopupService.executeTopupBill(userId, idempotencyKey, req, sessionId, ipAddress);
    }

    /** Top-up form inquiry; logs an intent row because the draft table references it. */
    @Transactional
    public AssistantChatResponse inquireTopupBill(String userId, AssistantTopupBillInquiryRequest inquiryRequest) {
        long startNs = System.nanoTime();
        String intentId = generateIntentId();
        BiConsumer<String, AssistantPayload> persistIntentNow = (outcome, payload) ->
                assistantIntentLogService.recordIntentLog(
                        userId,
                        intentId,
                        null,
                        AssistantEwalletTopupDraftService.FORM_TOPUP_SESSION_ID,
                        AssistantChannelEnum.TEXT.name(),
                        ParsedAction.TOPUP_EWALLET.name(),
                        outcome,
                        null,
                        inquiryRequest.amount(),
                        "top-up form",
                        "FORM",
                        AssistantRoutingTierEnum.TIER_0_GATEWAY.name(),
                        Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L),
                        payload
                );
        return assistantEwalletTopupDraftService.handleFormTopupInquiry(userId, intentId, inquiryRequest, persistIntentNow);
    }

    private AssistantChatResponse dispatchIntent(
            ResolvedChatIntent resolved,
            String intentId,
            BiConsumer<String, AssistantPayload> persistIntentNow
    ) {
        if (resolved.outOfScopeDetected()) {
            return new AssistantChatResponse(
                    intentId,
                    AssistantIntentTypeEnum.OUT_OF_SCOPE.name(),
                    resolveOutOfScopeReply(resolved.guardrailRejectionReason()),
                    null
            );
        }
        AssistantChatResponse confirmation = resolved.confirmationResponse();
        if (confirmation != null) {
            return new AssistantChatResponse(
                    intentId,
                    confirmation.intentType(),
                    confirmation.replyText(),
                    confirmation.payload()
            );
        }

        AssistantIntentHandler handler = intentHandlers.getOrDefault(resolved.resolvedAction(), fallbackHandler);
        return handler.handle(new IntentDispatchContext(resolved, intentId, persistIntentNow));
    }

    private void recordIntentLog(
            ResolvedChatIntent resolved,
            String intentId,
            String inputChannel,
            long startNs,
            String outcome,
            AssistantPayload payload
    ) {
        long latencyMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
        assistantIntentLogService.recordIntentLog(
                resolved.userId(),
                intentId,
                resolved.parentIntentId(),
                resolved.rawRequest().sessionId(),
                inputChannel,
                resolved.resolvedAction().name(),
                outcome,
                extractedAliasFor(resolved),
                resolved.resolvedAmount(),
                resolved.message(),
                resolved.modelVersion(),
                resolved.routingTier(),
                latencyMs,
                payload
        );
    }

    /** Recipient for transfers; provider code for top-ups, so a follow-up "200rb" knows which e-wallet. */
    private String extractedAliasFor(ResolvedChatIntent resolved) {
        if (resolved.recipientAlias() != null || resolved.resolvedAction() != ParsedAction.TOPUP_EWALLET) {
            return resolved.recipientAlias();
        }
        if (resolved.ewalletProvider() != null) {
            return resolved.ewalletProvider();
        }
        return assistantEwalletTopupDraftService.resolveProviderFromAliases(resolved.rawRequest().message()).orElse(null);
    }

    private static String resolveOutOfScopeReply(PromptGuardrailRejectionReasonEnum reason) {
        if (reason == null) {
            return AssistantReplyMessageEnum.OUT_OF_SCOPE.getTemplate();
        }
        return switch (reason) {
            case PRE_FILTER_PROMPT_INJECTION -> AssistantReplyMessageEnum.GUARDRAIL_PROMPT_INJECTION_REPLY.getTemplate();
            case PRE_FILTER_BLANK, PRE_FILTER_NO_WORDS, PRE_FILTER_GIBBERISH ->
                    AssistantReplyMessageEnum.GUARDRAIL_UNREADABLE_INPUT_REPLY.getTemplate();
        };
    }

    private String generateIntentId() {
        return AssistantIdPrefixEnum.INTENT.getPrefix() + CryptoHashUtil.newUuid().substring(0, 12);
    }
}
