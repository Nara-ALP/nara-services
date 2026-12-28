package id.bni.nara.module.assistant.service;

import id.bni.nara.common.config.PiiRedactionLoggingFilter;
import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.common.util.IndonesianNumberParser;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.assistant.ai.AiProviderRouter;
import id.bni.nara.module.assistant.ai.ExtractedNluIntent;
import id.bni.nara.module.assistant.ai.LlmNluProvider;
import id.bni.nara.module.assistant.ai.NluRoutingMode;
import id.bni.nara.module.assistant.ai.NluRoutingPolicy;
import id.bni.nara.module.assistant.ai.OnnxLocalNluProvider;
import id.bni.nara.module.assistant.ai.PromptGuardrail;
import id.bni.nara.module.assistant.model.constants.AssistantIntentTypeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantLlmActionEnum;
import id.bni.nara.module.assistant.model.constants.AssistantPolicyEnum;
import id.bni.nara.module.assistant.model.constants.AssistantReplyMessageEnum;
import id.bni.nara.module.assistant.model.constants.PromptGuardrailRejectionReasonEnum;
import id.bni.nara.module.assistant.model.constants.RoutingChoiceEnum;
import id.bni.nara.module.assistant.model.dto.internal.AssistantEdgeReply;
import id.bni.nara.module.assistant.model.dto.internal.ChatResolutionContext;
import id.bni.nara.module.assistant.model.dto.internal.ResolvedChatIntent;
import id.bni.nara.module.assistant.model.dto.request.AssistantChatRequest;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.RecipientSlotResolver;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedMutationCriteria;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.Tier0Result;
import id.bni.nara.module.assistant.parser.TransferFollowUpParser;
import id.bni.nara.module.assistant.service.resolver.AssistantFollowUpResolver;
import id.bni.nara.module.assistant.service.resolver.AssistantSelfServiceResolver;
import id.bni.nara.module.assistant.support.AssistantEdgeCaseHandler;
import id.bni.nara.module.assistant.support.AssistantFinancialCalculator;
import id.bni.nara.module.transactions.model.constants.LedgerCategoryCodeEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Orchestrates incoming assistant messages through the ordered NLU pipeline:
 * guardrail -> edge cases -> routing choice -> self-service info -> Tier-0/ONNX routing ->
 * multi-turn follow-ups -> self-service FAQ/menu/calculator -> LLM fallback.
 * Detailed follow-up and self-service logic is delegated to {@link AssistantFollowUpResolver}
 * and {@link AssistantSelfServiceResolver} (SRP).
 */
@Slf4j
@Service
public class AssistantIntentResolver {

    /**
     * Defense-in-depth domain sanity signals for Tier-1/Tier-2 fallback predictions when Tier-0 found no action.
     * Prevents spurious ONNX intensifier activations (e.g. "parah banget lu", "apasi gajelas") from triggering
     * financial anomaly or quest cards on completely unrelated text.
     */
    private static final Pattern ANOMALY_DOMAIN_SIGNAL = Pattern.compile(
            "(?i)\\b(?:uang|duit\\w*|saldo\\w*|gaji\\w*|dompet\\w*|tabungan|rekening|pengeluaran\\w*|pemasukan\\w*"
                    + "|belanja\\w*|jajan\\w*|makan\\w*|minum\\w*|kopi|ngopi|transaksi|mutasi|biaya|tagihan|bayar\\w*"
                    + "|boros\\w*|bengkak|boncos|tekor|hedon|khilaf|hemat|mahal\\w*|tipis|terkuras|kuras|melayang|habis|abis|ludes|bocor\\w*"
                    + "|gaya\\s+hidup|keuangan|kas|naik\\w*|lonjak\\w*|anomali|spend\\w*|expense\\w*|budget)\\b"
    );
    private static final Pattern QUEST_DOMAIN_SIGNAL = Pattern.compile(
            "(?i)\\b(?:quest|misi\\w*|tantangan|challenge\\w*|progres\\w*|progress|xp|level|lv\\.?\\s*\\d*"
                    + "|badge\\w*|lencana|voucher\\w*|kupon|diskon|reward\\w*|hadiah|poin|point\\w*|streak|target"
                    + "|pencapaian|achievement|stempel|stamp|klaim|claim|rpg|wrapped|sahabat|profil|tuntas|selesai\\w*)\\b"
    );

    private final Tier0IndonesianParser tier0Parser;
    private final RecipientSlotResolver recipientSlotResolver;
    private final AiProviderRouter aiProviderRouter;
    private final TransferFollowUpService transferFollowUpService;
    private final AssistantEdgeCaseHandler edgeCaseHandler;
    private final AssistantEwalletTopupDraftService assistantEwalletTopupDraftService;
    private final AssistantFollowUpResolver followUpResolver;
    private final AssistantSelfServiceResolver selfServiceResolver;

    @Autowired
    public AssistantIntentResolver(
            Tier0IndonesianParser tier0Parser,
            RecipientSlotResolver recipientSlotResolver,
            AiProviderRouter aiProviderRouter,
            TransferFollowUpService transferFollowUpService,
            AssistantEdgeCaseHandler edgeCaseHandler,
            AssistantEwalletTopupDraftService assistantEwalletTopupDraftService,
            AssistantFollowUpResolver followUpResolver,
            AssistantSelfServiceResolver selfServiceResolver
    ) {
        this.tier0Parser = tier0Parser;
        this.recipientSlotResolver = recipientSlotResolver;
        this.aiProviderRouter = aiProviderRouter;
        this.transferFollowUpService = transferFollowUpService;
        this.edgeCaseHandler = edgeCaseHandler;
        this.assistantEwalletTopupDraftService = assistantEwalletTopupDraftService;
        this.followUpResolver = followUpResolver;
        this.selfServiceResolver = selfServiceResolver;
    }

    public AssistantIntentResolver(
            Tier0IndonesianParser tier0Parser,
            RecipientSlotResolver recipientSlotResolver,
            AiProviderRouter aiProviderRouter,
            TransferFollowUpService transferFollowUpService,
            TransferFollowUpParser transferFollowUpParser,
            AssistantTransferService assistantTransferService,
            AssistantEdgeCaseHandler edgeCaseHandler,
            AssistantEwalletTopupDraftService assistantEwalletTopupDraftService,
            WondrFaqService wondrFaqService,
            AssistantFinancialCalculator financialCalculator
    ) {
        this(
                tier0Parser,
                recipientSlotResolver,
                aiProviderRouter,
                transferFollowUpService,
                edgeCaseHandler,
                assistantEwalletTopupDraftService,
                new AssistantFollowUpResolver(
                        tier0Parser, transferFollowUpService, transferFollowUpParser, assistantTransferService),
                new AssistantSelfServiceResolver(
                        tier0Parser, assistantTransferService, assistantEwalletTopupDraftService,
                        wondrFaqService, financialCalculator)
        );
    }

    public AssistantIntentResolver(
            Tier0IndonesianParser tier0Parser,
            RecipientSlotResolver recipientSlotResolver,
            AiProviderRouter aiProviderRouter,
            TransferFollowUpService transferFollowUpService,
            TransferFollowUpParser transferFollowUpParser,
            AssistantTransferService assistantTransferService,
            AssistantEdgeCaseHandler edgeCaseHandler,
            AssistantEwalletTopupDraftService assistantEwalletTopupDraftService
    ) {
        this(
                tier0Parser,
                recipientSlotResolver,
                aiProviderRouter,
                transferFollowUpService,
                transferFollowUpParser,
                assistantTransferService,
                edgeCaseHandler,
                assistantEwalletTopupDraftService,
                new WondrFaqService(),
                new AssistantFinancialCalculator(tier0Parser)
        );
    }

    public ResolvedChatIntent resolve(String userId, AssistantChatRequest req) {
        ChatResolutionContext context = new ChatResolutionContext(userId, req);

        Optional<PromptGuardrailRejectionReasonEnum> guardrailRejection =
                PromptGuardrail.evaluatePreFilterRejection(context.getMessage());
        if (guardrailRejection.isPresent()) {
            context.applyGuardrailRejection(guardrailRejection.get());
            return context.toResolvedIntent();
        }

        Optional<AssistantEdgeReply> edge = edgeCaseHandler.tryHandle(userId, req, context.getMessage());
        if (edge.isPresent()) {
            context.applyEdgeReply(edge.get());
            return context.toResolvedIntent();
        }

        Optional<ChatResolutionContext> routingChoice = resolveRoutingChoice(context);
        if (routingChoice.isPresent()) {
            return routingChoice.get().toResolvedIntent();
        }

        selfServiceResolver.resolveServiceInfo(context);
        if (context.getConfirmationResponse() != null) {
            return context.toResolvedIntent();
        }

        applyTier0AndOnnxRouting(context);
        followUpResolver.resolvePendingSuggestionConfirmation(context);
        followUpResolver.resolveActiveDraftFollowUp(context, () -> getOrFetchLlmIntent(context));
        askRoutingClarification(context);
        followUpResolver.resolvePendingTransferSlot(context);
        followUpResolver.resolveRecentMutationFollowUp(context);
        selfServiceResolver.resolveDeterministicCalculator(context);
        selfServiceResolver.resolveEducationalFaqBeforeMenu(context);
        selfServiceResolver.resolveMenuShortcut(context);
        selfServiceResolver.resolveFallbackFaq(context);
        resolveLlmFallback(context);
        return context.toResolvedIntent();
    }

    private void applyTier0AndOnnxRouting(ChatResolutionContext context) {
        Tier0Result tier0 = tier0Parser.parse(context.getMessage());
        context.applyTier0(tier0);

        if (context.getResolvedAction() == ParsedAction.UNKNOWN || context.isSingleWord()) {
            return;
        }

        Optional<OnnxLocalNluProvider.Analysis> analysis = aiProviderRouter.onnxAnalysisForRouting(context.getMessage());
        if (analysis.isEmpty()) {
            return;
        }

        var detail = analysis.get().detail();
        NluRoutingPolicy.Decision decision = NluRoutingPolicy.decide(withAdminAliasProvider(tier0, context.getMessage()), detail);
        if (!decision.changesRouting()) {
            return;
        }

        NluRoutingMode mode = aiProviderRouter.onnxRoutingMode();
        log.warn("NLU_ROUTING_DISAGREEMENT mode={} tier0={} model={} p1={} margin={} decision={} msg=\"{}\"",
                mode.name().toLowerCase(Locale.ROOT), tier0.action(), detail.gatedLabel(),
                String.format("%.3f", detail.p1()), String.format("%.3f", detail.margin()),
                decision.reason(), PiiRedactionLoggingFilter.redact(context.getMessage()));

        if (mode == NluRoutingMode.ASK && NluRoutingPolicy.needsUserChoice(tier0.action(), decision)) {
            context.proposeRoutingAlternative(decision.action());
            return;
        }
        if (mode == NluRoutingMode.ASK && decision.outcome() == NluRoutingPolicy.Outcome.REJECT_OUT_OF_SCOPE) {
            context.applyTier0(tier0Parser.slotsFor(ParsedAction.UNKNOWN, context.getMessage()));
            return;
        }
        if (mode != NluRoutingMode.ENFORCE && mode != NluRoutingMode.ASK) {
            return;
        }
        if (decision.outcome() == NluRoutingPolicy.Outcome.REJECT_OUT_OF_SCOPE) {
            context.applyOnnxOutOfScope();
            return;
        }

        Tier0Result reread = tier0Parser.slotsFor(decision.action(), context.getMessage());
        String resolvedAlias = resolveTransferAliasIfMissing(context.getUserId(), context.getMessage(), decision.action(), reread.recipientAlias());
        context.applyOnnxEnforceOverride(decision.action(), reread, resolvedAlias);
    }

    private void askRoutingClarification(ChatResolutionContext context) {
        if (!context.canAskRoutingClarification()) {
            return;
        }
        Optional<RoutingChoiceEnum> parserChoice = RoutingChoiceEnum.of(context.getResolvedAction());
        Optional<RoutingChoiceEnum> modelChoice = RoutingChoiceEnum.of(context.getRoutingAlternative());
        if (parserChoice.isEmpty() || modelChoice.isEmpty()) {
            return;
        }
        context.applyRoutingClarification(AssistantChatResponse.textOnly(null, AssistantIntentTypeEnum.CLARIFICATION,
                AssistantReplyMessageEnum.ROUTING_CLARIFICATION.format(
                        parserChoice.get().getLabel(), modelChoice.get().getLabel(),
                        parserChoice.get().getKeyword(), modelChoice.get().getKeyword())));
    }

    private Optional<ChatResolutionContext> resolveRoutingChoice(ChatResolutionContext context) {
        Optional<RoutingChoiceEnum> choice = RoutingChoiceEnum.matchReply(context.getMessage());
        if (choice.isEmpty() || context.hasSelectedOption()) {
            return Optional.empty();
        }
        AssistantChatRequest reply = context.getRawRequest();
        return transferFollowUpService.findPendingRoutingQuestion(context.getUserId(), reply.sessionId())
                .map(original -> {
                    ChatResolutionContext earlier = new ChatResolutionContext(context.getUserId(), new AssistantChatRequest(
                            reply.sessionId(), original, reply.preferredSourceAccountId(), null, null));
                    Tier0Result slots = withAdminAliasProvider(
                            tier0Parser.slotsFor(choice.get().getAction(), original), original);
                    earlier.applyRoutingChoice(slots, resolveTransferAliasIfMissing(
                            context.getUserId(), original, slots.action(), slots.recipientAlias()));
                    return earlier;
                });
    }

    private Tier0Result withAdminAliasProvider(Tier0Result tier0, String message) {
        if (tier0.action() != ParsedAction.TOPUP_EWALLET || tier0.ewalletProvider() != null) {
            return tier0;
        }
        return assistantEwalletTopupDraftService.resolveProviderFromAliases(message)
                .map(code -> new Tier0Result(tier0.action(), tier0.amount(), tier0.recipientAlias(), code,
                        tier0.ewalletHint(), tier0.mutationCriteria()))
                .orElse(tier0);
    }

    private void resolveLlmFallback(ChatResolutionContext context) {
        if (!context.canAttemptLlmFallback()) {
            return;
        }

        Optional<ExtractedNluIntent> extractedIntentOpt = getOrFetchLlmIntent(context);
        if (extractedIntentOpt.isEmpty()) {
            return;
        }

        ExtractedNluIntent extractedIntent = extractedIntentOpt.get();
        if (AssistantIntentTypeEnum.OUT_OF_SCOPE.name().equalsIgnoreCase(extractedIntent.action())) {
            context.applyLlmOutOfScope(context.getCachedLlmProviderId());
            return;
        }

        double minConfidence = AssistantPolicyEnum.LLM_MIN_CONFIDENCE_PERCENT.asPercentRate();
        if (extractedIntent.confidence() < minConfidence) {
            return;
        }

        ParsedAction resolvedAction = AssistantLlmActionEnum.toParsedAction(extractedIntent.action());
        if (!hasExpectedDomainSignalForFallback(resolvedAction, context.getMessage())) {
            context.applyLlmOutOfScope(context.getCachedLlmProviderId());
            return;
        }
        String recipientAlias = context.getRecipientAlias() != null
                ? context.getRecipientAlias()
                : extractedIntent.recipientAlias();
        recipientAlias = resolveTransferAliasIfMissing(
                context.getUserId(), context.getMessage(), resolvedAction, recipientAlias
        );
        ParsedMutationCriteria resolvedCriteria =
                resolveLlmMutationCriteria(context, resolvedAction, extractedIntent);

        context.applyLlmIntent(
                context.getCachedLlmProviderId(),
                resolvedAction,
                extractedIntent,
                recipientAlias,
                resolvedCriteria
        );
    }

    private Optional<ExtractedNluIntent> getOrFetchLlmIntent(ChatResolutionContext context) {
        if (!context.hasCachedLlmIntent()) {
            LlmNluProvider activeProvider = aiProviderRouter.activeLlmProvider();
            context.cacheLlmResult(activeProvider.providerId(), activeProvider.extractIntent(context.getMessage())
                    .map(intent -> sanitizeLlmIntent(intent, context.getMessage())));
        }
        return context.getCachedLlmIntent();
    }

    private ExtractedNluIntent sanitizeLlmIntent(ExtractedNluIntent intent, String message) {
        String period = isValidPeriod(intent.period()) ? intent.period() : null;
        String categoryCode = CategoryMetaCatalog.isKnown(intent.categoryCode())
                ? intent.categoryCode().toUpperCase(Locale.ROOT) : null;
        Long amount = IndonesianNumberParser.findAmountSpans(message).isEmpty() ? null : intent.amount();
        return new ExtractedNluIntent(intent.action(), intent.recipientAlias(), amount, intent.ewalletProvider(),
                intent.ewalletHint(), categoryCode, period, intent.keywordFilter(), intent.confidence());
    }

    private static boolean hasExpectedDomainSignalForFallback(ParsedAction action, String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        return switch (action) {
            case SPENDING_ANOMALY -> ANOMALY_DOMAIN_SIGNAL.matcher(message).find();
            case QUEST_PROGRESS -> QUEST_DOMAIN_SIGNAL.matcher(message).find();
            default -> true;
        };
    }

    private static boolean isValidPeriod(String period) {
        if (period == null) {
            return false;
        }
        try {
            YearMonth.parse(period);
            return true;
        } catch (DateTimeParseException ex) {
            return false;
        }
    }

    private String resolveTransferAliasIfMissing(
            String userId,
            String message,
            ParsedAction action,
            String currentAlias
    ) {
        if (action == ParsedAction.TRANSFER && (currentAlias == null || currentAlias.isBlank())) {
            return recipientSlotResolver.resolveAliasForUser(userId, message).orElse(null);
        }
        return currentAlias;
    }

    private ParsedMutationCriteria resolveLlmMutationCriteria(
            ChatResolutionContext context,
            ParsedAction action,
            ExtractedNluIntent extractedIntent
    ) {
        if (action != ParsedAction.MUTATION_QUERY || context.getMutationCriteria() != null) {
            return context.getMutationCriteria();
        }
        ParsedMutationCriteria local = tier0Parser.parseMutationCriteria(tier0Parser.normalizeTypos(context.getMessage()));
        boolean localHasFilter = local.categoryCode() != null || local.keywordFilter() != null;
        if (local.hasDateRange() || local.isIncomeQuery() || (localHasFilter && extractedIntent.period() == null)) {
            return local;
        }
        if (localHasFilter) {
            return new ParsedMutationCriteria(extractedIntent.period(), WibTimeUtil.formatMonthLabel(extractedIntent.period()),
                    local.categoryCode(), local.categoryLabel(), local.keywordFilter(), false);
        }
        String period = extractedIntent.period() != null ? extractedIntent.period() : WibTimeUtil.currentPeriodYm();
        String categoryName = extractedIntent.categoryCode() != null
                ? CategoryMetaCatalog.get(extractedIntent.categoryCode()).name()
                : AssistantReplyMessageEnum.ALL_EXPENSES_LABEL.getTemplate();
        return new ParsedMutationCriteria(
                period,
                WibTimeUtil.formatMonthLabel(period),
                extractedIntent.categoryCode(),
                categoryName,
                extractedIntent.keywordFilter(),
                LedgerCategoryCodeEnum.SALARY.name().equals(extractedIntent.categoryCode())
        );
    }
}
