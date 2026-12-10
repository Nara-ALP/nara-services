package id.bni.nara.module.assistant.service;

import id.bni.nara.common.config.FeeProperties;
import id.bni.nara.common.config.PiiRedactionLoggingFilter;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.AccountMaskingUtil;
import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.common.util.CryptoHashUtil;
import id.bni.nara.common.util.IdrFormatter;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.mapper.AccountMapper;
import id.bni.nara.module.accounts.model.dto.response.AccountItemDto;
import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.accounts.model.entity.EwalletAccount;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.accounts.repository.EwalletAccountRepository;
import id.bni.nara.module.assistant.ai.AiProviderRouter;
import id.bni.nara.module.assistant.ai.ExtractedNluIntent;
import id.bni.nara.module.assistant.ai.LlmNluProvider;
import id.bni.nara.module.assistant.ai.NluRoutingMode;
import id.bni.nara.module.assistant.ai.NluRoutingPolicy;
import id.bni.nara.module.assistant.ai.OnnxLocalNluProvider;
import id.bni.nara.module.assistant.ai.PromptGuardrail;
import id.bni.nara.module.assistant.model.dto.request.AssistantChatRequest;
import id.bni.nara.module.assistant.model.dto.request.AssistantTopupBillExecuteRequest;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.model.dto.response.AssistantDisambiguationPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantInsufficientBalancePayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantMutationQueryPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantNotFoundPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantQuestProgressPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantRecipientCandidateDto;
import id.bni.nara.module.assistant.model.dto.response.AssistantSpendingAnomalyPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantTopupBillMultiPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantTopupBillOptionDto;
import id.bni.nara.module.assistant.model.dto.response.AssistantTopupBillPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantTransferPayload;
import id.bni.nara.module.assistant.model.dto.response.AssistantVoiceResponse;
import id.bni.nara.module.assistant.model.dto.response.AssistantVoiceTranscribeResponse;
import id.bni.nara.module.assistant.model.dto.response.PendingTargetDto;
import id.bni.nara.module.assistant.model.dto.response.SpendingAnomalyItemDto;
import id.bni.nara.module.assistant.parser.ConversationEdgeCases;
import id.bni.nara.module.assistant.parser.RecipientSlotResolver;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedMutationCriteria;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.Tier0Result;
import id.bni.nara.module.auth.service.PinVerificationService;
import id.bni.nara.module.gamification.model.dto.response.QuestItemDto;
import id.bni.nara.module.gamification.service.GamificationService;
import id.bni.nara.module.gamification.service.QuestSyncService;
import id.bni.nara.module.insights.model.dto.response.CategoryTransactionItemDto;
import id.bni.nara.module.insights.model.constants.TransactionMethodLabelEnum;
import id.bni.nara.module.privacy.service.PrivacyService;
import id.bni.nara.module.transfers.model.dto.response.ReceiptRecipientDto;
import id.bni.nara.module.transfers.model.dto.response.ReceiptSourceAccountDto;
import id.bni.nara.module.transfers.model.dto.response.TransferInquiryDataDto;
import id.bni.nara.module.transfers.model.dto.response.TransferReceiptDataDto;
import id.bni.nara.module.transfers.service.TransfersService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class AssistantService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AssistantService.class);

    private static final int DRAFT_TTL_MINUTES = 5;
    private static final String OUT_OF_SCOPE_REPLY =
            "Maaf, pertanyaan tersebut berada di luar layanan perbankan NARA. "
                    + "Saya bisa membantu transfer, isi e-wallet, cek mutasi, deteksi pengeluaran boros, atau progres Quest harianmu.";

    private final JdbcTemplate jdbcTemplate;
    private final AccountRepository accountRepository;
    private final EwalletAccountRepository ewalletRepository;
    private final AccountMapper accountMapper;
    private final Tier0IndonesianParser tier0Parser;
    private final RecipientSlotResolver recipientSlotResolver;
    private final AiProviderRouter aiProviderRouter;
    private final TransfersService transfersService;
    private final PinVerificationService pinVerificationService;
    private final GamificationService gamificationService;
    private final QuestSyncService questSyncService;
    private final PrivacyService privacyService;
    private final ObjectMapper objectMapper;
    private final FeeProperties feeProperties;
    private final TransferFollowUpService transferFollowUpService;
    private final ConversationEdgeCases conversationEdgeCases;

    public AssistantService(
            JdbcTemplate jdbcTemplate,
            AccountRepository accountRepository,
            EwalletAccountRepository ewalletRepository,
            AccountMapper accountMapper,
            Tier0IndonesianParser tier0Parser,
            RecipientSlotResolver recipientSlotResolver,
            AiProviderRouter aiProviderRouter,
            TransfersService transfersService,
            PinVerificationService pinVerificationService,
            GamificationService gamificationService,
            QuestSyncService questSyncService,
            PrivacyService privacyService,
            ObjectMapper objectMapper,
            FeeProperties feeProperties,
            TransferFollowUpService transferFollowUpService,
            ConversationEdgeCases conversationEdgeCases
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.accountRepository = accountRepository;
        this.ewalletRepository = ewalletRepository;
        this.accountMapper = accountMapper;
        this.tier0Parser = tier0Parser;
        this.recipientSlotResolver = recipientSlotResolver;
        this.aiProviderRouter = aiProviderRouter;
        this.transfersService = transfersService;
        this.pinVerificationService = pinVerificationService;
        this.gamificationService = gamificationService;
        this.questSyncService = questSyncService;
        this.privacyService = privacyService;
        this.objectMapper = objectMapper;
        this.feeProperties = feeProperties;
        this.transferFollowUpService = transferFollowUpService;
        this.conversationEdgeCases = conversationEdgeCases;
    }

    @Transactional
    public AssistantChatResponse chat(String userId, AssistantChatRequest req, String inputChannel) {
        long startNs = System.nanoTime();
        String message = req.message().trim();

        String routingTier = "TIER_0_GATEWAY";
        String modelVersion = "tier0-regex-v1";
        ParsedAction resolvedAction = ParsedAction.UNKNOWN;
        Long resolvedAmount = null;
        String recipientAlias = null;
        String ewalletProvider = null;
        String ewalletHint = null;
        ParsedMutationCriteria mutCriteria = null;
        boolean outOfScopeDetected = false;
        TransferFollowUpService.ActiveDraft followUpDraft = null;
        TransferFollowUpService.FollowUpSlots followUpSlots = null;
        AssistantChatRequest effectiveReq = req;
        AssistantChatResponse confirmationResponse = null;
        boolean confirmationIsSuggestion = false;
        boolean confirmationHandled = false;

        // Guardrail Layer 1: block gibberish & prompt-injection/override before Tier-0 regex or ONNX runs
        boolean guardrailRejected = PromptGuardrail.checkPreFilterRejection(message).isPresent();
        // Edge cases (cancel, complaint, scheduling, several amounts, small talk) are answered before Tier-0
        // and the model, which would read most of them as a new transfer (docs/NLU_ASSISTANT.md, "Edge case").
        EdgeReply edge = guardrailRejected ? null : edgeCaseReply(userId, req, message);
        if (guardrailRejected) {
            routingTier = "TIER_1_SLM";
            modelVersion = "guardrail-pre-v1";
            outOfScopeDetected = true;
        } else if (edge != null) {
            modelVersion = "tier0-edge-v1";
            resolvedAction = edge.action();
            confirmationResponse = edge.response();
        } else {
            Tier0Result t0 = tier0Parser.parse(message);
            resolvedAction = t0.action();
            resolvedAmount = t0.amount();
            recipientAlias = t0.recipientAlias();
            ewalletProvider = t0.ewalletProvider();
            ewalletHint = t0.ewalletHint();
            mutCriteria = t0.mutationCriteria();

            // Model-assisted routing: when Tier-0 matched, ask the local model whether it agrees. In SHADOW mode
            // only the disagreement is logged; in ENFORCE mode NluRoutingPolicy decides (docs/NLU_ASSISTANT.md).
            // One word ("transfer", "mutasi") gives the model too little context to overrule Tier-0.
            boolean singleWord = message.split("\\s+").length < 2;
            if (resolvedAction != ParsedAction.UNKNOWN && !singleWord) {
                Optional<OnnxLocalNluProvider.Analysis> analysis = aiProviderRouter.onnxAnalysisForRouting(message);
                if (analysis.isPresent()) {
                    NluRoutingPolicy.Decision decision = NluRoutingPolicy.decide(t0, analysis.get().detail());
                    if (decision.changesRouting()) {
                        var d = analysis.get().detail();
                        boolean enforce = aiProviderRouter.onnxRoutingMode() == NluRoutingMode.ENFORCE;
                        log.warn("NLU_ROUTING_DISAGREEMENT mode={} tier0={} model={} p1={} margin={} decision={} msg=\"{}\"",
                                enforce ? "enforce" : "shadow", t0.action(), d.gatedLabel(),
                                String.format("%.3f", d.p1()), String.format("%.3f", d.margin()),
                                decision.reason(), PiiRedactionLoggingFilter.redact(message));
                        if (enforce) {
                            routingTier = "TIER_1_SLM";
                            modelVersion = "onnx-bert-v1";
                            if (decision.outcome() == NluRoutingPolicy.Outcome.REJECT_OUT_OF_SCOPE) {
                                outOfScopeDetected = true;
                            } else {
                                Tier0Result reread = tier0Parser.slotsFor(decision.action(), message);
                                resolvedAction = decision.action();
                                resolvedAmount = reread.amount();
                                recipientAlias = reread.recipientAlias();
                                ewalletProvider = reread.ewalletProvider();
                                ewalletHint = reread.ewalletHint();
                                mutCriteria = reread.mutationCriteria();
                                if (resolvedAction == ParsedAction.TRANSFER
                                        && (recipientAlias == null || recipientAlias.isBlank())) {
                                    recipientAlias = recipientSlotResolver.resolveAliasForUser(userId, message).orElse(null);
                                }
                            }
                        }
                    }
                }
            }

            // Answer to "Tidak ada nama rino ... maksudnya Rina?": a draft is only created after the user
            // confirms (tap a card, "iya", or typing the name). "bukan" asks for the name again.
            boolean hasSelectedOption = req.selectedOptionId() != null && !req.selectedOptionId().isBlank();
            if (!outOfScopeDetected && (resolvedAction == ParsedAction.UNKNOWN || hasSelectedOption)) {
                Optional<TransferFollowUpService.PendingSuggestion> pending =
                        transferFollowUpService.findPendingSuggestion(userId, req.sessionId());
                if (pending.isPresent()) {
                    TransferFollowUpService.PendingSuggestion ps = pending.get();
                    TransferFollowUpService.ConfirmationReply reply = transferFollowUpService.classifyReply(message);
                    TransferFollowUpService.SuggestedRecipient chosen = null;
                    if (hasSelectedOption) {
                        chosen = ps.candidates().stream()
                                .filter(c -> c.id().equals(req.selectedOptionId().trim()))
                                .findFirst().orElse(null);
                    }
                    if (chosen == null && reply == TransferFollowUpService.ConfirmationReply.YES && ps.candidates().size() == 1) {
                        chosen = ps.candidates().getFirst();
                    }
                    if (chosen == null && reply != TransferFollowUpService.ConfirmationReply.NO) {
                        chosen = transferFollowUpService.pickCandidateByName(message, ps.candidates()).orElse(null);
                    }

                    if (chosen != null) {
                        confirmationHandled = true;
                        effectiveReq = new AssistantChatRequest(req.sessionId(), req.message(),
                                req.preferredSourceAccountId(), chosen.id(), req.intentHint());
                        resolvedAction = ParsedAction.TRANSFER;
                        resolvedAmount = ps.amount();
                        recipientAlias = chosen.displayName();
                        modelVersion = "tier0-context-v1";
                        // Confirming a new recipient for an existing draft revises that draft.
                        Optional<TransferFollowUpService.ActiveDraft> active =
                                transferFollowUpService.findActiveDraft(userId, req.sessionId());
                        if (active.isPresent()) {
                            followUpDraft = active.get();
                            followUpSlots = new TransferFollowUpService.FollowUpSlots(ps.amount(), null, null);
                        }
                    } else if (reply == TransferFollowUpService.ConfirmationReply.NO) {
                        confirmationHandled = true;
                        resolvedAction = ParsedAction.TRANSFER;
                        modelVersion = "tier0-context-v1";
                        confirmationResponse = new AssistantChatResponse(null, "CLARIFICATION",
                                "Oke, bukan itu. Siapa nama penerimanya? Sebutkan nama dan nominalnya ya, misalnya \"Transfer ke Rina 200rb\".",
                                null);
                    } else if (reply == TransferFollowUpService.ConfirmationReply.YES) {
                        // "iya" while several contacts were suggested: ask which one, keep the suggestion pending.
                        confirmationHandled = true;
                        confirmationIsSuggestion = true;
                        resolvedAction = ParsedAction.TRANSFER;
                        resolvedAmount = ps.amount();
                        recipientAlias = ps.queryName();
                        modelVersion = "tier0-context-v1";
                        List<Map<String, Object>> rows = ps.candidates().stream()
                                .map(c -> findRecipientById(userId, c.id()).orElse(null))
                                .filter(Objects::nonNull)
                                .toList();
                        confirmationResponse = new AssistantChatResponse(null, "DISAMBIGUATION",
                                "Ada beberapa kontak yang mirip dengan \"" + ps.queryName()
                                        + "\". Pilih salah satu di bawah atau sebutkan namanya ya.",
                                buildDisambiguationPayload(ps.queryName(), ps.amount(), rows));
                    }
                    // Otherwise the user moved on to something else: route the message normally.
                }
            }

            // Multi-turn context: a slot-only message ("jadinya 500k aja deh", "eh ke budi aja",
            // "pakai rekening bisnis") revises this session's active transfer draft. Complete new
            // commands ("transfer ke budi 100k") and other intents (mutasi, topup, quest) skip this.
            boolean fullTransferCommand = resolvedAction == ParsedAction.TRANSFER
                    && recipientAlias != null && resolvedAmount != null;
            LlmNluProvider activeProvider = null;
            Optional<ExtractedNluIntent> nluOpt = null;
            if (!outOfScopeDetected && !confirmationHandled
                    && (resolvedAction == ParsedAction.UNKNOWN || resolvedAction == ParsedAction.TRANSFER) && !fullTransferCommand) {
                Optional<TransferFollowUpService.ActiveDraft> active =
                        transferFollowUpService.findActiveDraft(userId, req.sessionId());
                if (active.isPresent()) {
                    TransferFollowUpService.FollowUpSlots slots = transferFollowUpService.extractSlots(userId, message);
                    // "tambah 50rb lagi", "kurangi 20rb", "setengahnya": relative to the draft, not a new amount.
                    Optional<TransferFollowUpService.RelativeAmount> relative =
                            transferFollowUpService.relativeAmount(message, active.get().amount());
                    boolean relativeRevision = relative.isPresent();
                    if (relative.isPresent() && !relative.get().valid()) {
                        confirmationHandled = true;
                        resolvedAction = ParsedAction.TRANSFER;
                        modelVersion = "tier0-context-v1";
                        confirmationResponse = new AssistantChatResponse(null, "CLARIFICATION",
                                "Hasilnya jadi nol atau minus (" + relative.get().note() + "). Mau diubah jadi berapa nominalnya?",
                                null);
                        slots = new TransferFollowUpService.FollowUpSlots(null, null, null);
                    } else if (relative.isPresent()) {
                        slots = slots.withRelativeAmount(relative.get());
                    }
                    // An amount inside other words is weak evidence: "kenapa saldo 500k ku hilang" is an anomaly
                    // question, not a revision. When Tier-0 is unsure, let the NLU model veto a confident other intent.
                    // Bare "300k aja" is skipped: the model sees too little context and may guess TOPUP.
                    if (!slots.isEmpty() && resolvedAction == ParsedAction.UNKNOWN && !relativeRevision
                            && !transferFollowUpService.isBareAmountRevision(message)) {
                        activeProvider = aiProviderRouter.activeLlmProvider();
                        nluOpt = activeProvider.extractIntent(message);
                        boolean otherIntent = nluOpt.isPresent()
                                && nluOpt.get().confidence() >= 0.45
                                && mapLlmAction(nluOpt.get().action()) != ParsedAction.TRANSFER
                                && mapLlmAction(nluOpt.get().action()) != ParsedAction.UNKNOWN;
                        if (otherIntent) {
                            slots = new TransferFollowUpService.FollowUpSlots(null, null, null);
                        }
                    }
                    if (!slots.isEmpty()) {
                        followUpDraft = active.get();
                        followUpSlots = slots;
                        resolvedAction = ParsedAction.TRANSFER;
                        modelVersion = "tier0-context-v1";
                        resolvedAmount = slots.amount() != null ? slots.amount() : followUpDraft.amount();
                        recipientAlias = slots.recipientQuery() != null ? slots.recipientQuery() : followUpDraft.holderName();
                    }
                }
            }

            // Tier-1 Local ONNX BERT (default) or Tier-2 Cloud LLM fallback when Tier-0 returns UNKNOWN
            // A lone word Tier-0 does not know ("oke", "andi", "100rb") gets the help reply, not a model guess.
            if (!outOfScopeDetected && !confirmationHandled && resolvedAction == ParsedAction.UNKNOWN && !singleWord) {
                if (nluOpt == null) {
                    activeProvider = aiProviderRouter.activeLlmProvider();
                    nluOpt = activeProvider.extractIntent(message);
                }
                if (nluOpt.isPresent()) {
                    ExtractedNluIntent nlu = nluOpt.get();
                    boolean isTier1Slm = "onnx-bert-v1".equals(activeProvider.providerId());
                    if ("OUT_OF_SCOPE".equalsIgnoreCase(nlu.action())) {
                        routingTier = isTier1Slm ? "TIER_1_SLM" : "TIER_2_LLM";
                        modelVersion = activeProvider.providerId();
                        outOfScopeDetected = true;
                    } else if (nlu.confidence() >= 0.45) {
                        routingTier = isTier1Slm ? "TIER_1_SLM" : "TIER_2_LLM";
                        modelVersion = activeProvider.providerId();
                        resolvedAction = mapLlmAction(nlu.action());
                        if (resolvedAmount == null && nlu.amount() != null && nlu.amount() > 0) {
                            resolvedAmount = nlu.amount();
                        }
                        if (recipientAlias == null) recipientAlias = nlu.recipientAlias();
                        if (ewalletProvider == null) ewalletProvider = nlu.ewalletProvider();
                        if (ewalletHint == null) ewalletHint = nlu.ewalletHint();
                        if (resolvedAction == ParsedAction.TRANSFER
                                && (recipientAlias == null || recipientAlias.isBlank())) {
                            recipientAlias = recipientSlotResolver.resolveAliasForUser(userId, message).orElse(null);
                        }
                        ParsedMutationCriteria localWindow = resolvedAction == ParsedAction.MUTATION_QUERY && mutCriteria == null
                                ? tier0Parser.parseMutationCriteria(message) : null;
                        if (localWindow != null && localWindow.hasDateRange()) {
                            // "hari ini", "minggu ini", ...: the NLU intent only carries a month, keep the window.
                            mutCriteria = localWindow;
                        } else if (resolvedAction == ParsedAction.MUTATION_QUERY && mutCriteria == null) {
                            String p = nlu.period() != null ? nlu.period() : WibTimeUtil.currentPeriodYm();
                            String catName = nlu.categoryCode() != null
                                    ? CategoryMetaCatalog.get(nlu.categoryCode()).name()
                                    : "Semua Pengeluaran";
                            mutCriteria = new ParsedMutationCriteria(p, WibTimeUtil.formatMonthLabel(p),
                                    nlu.categoryCode(), catName, nlu.keywordFilter(), "SALARY".equals(nlu.categoryCode()));
                        }
                    }
                }
            }
        }

        String intentId = "intent_" + CryptoHashUtil.newUuid().substring(0, 12);
        final String finalModelVersion = modelVersion;
        final String finalRoutingTier = routingTier;
        final String finalAlias = recipientAlias;
        final Long finalAmount = resolvedAmount;

        final ParsedAction finalAction = resolvedAction;
        final String parentIntentId = followUpDraft != null ? followUpDraft.intentId() : null;
        java.util.function.BiConsumer<String, AssistantPayload> persistIntentNow = (outcome, payload) -> {
            long latencyMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            logIntent(userId, intentId, parentIntentId, req.sessionId(), inputChannel,
                    finalAction.name(),
                    outcome, finalAlias, finalAmount, message, finalModelVersion, finalRoutingTier, latencyMs, payload);
        };
        final TransferFollowUpService.ActiveDraft finalFollowUpDraft = followUpDraft;
        final TransferFollowUpService.FollowUpSlots finalFollowUpSlots = followUpSlots;
        final AssistantChatRequest routedReq = effectiveReq;

        boolean[] alreadyLogged = {false};
        AssistantChatResponse response = outOfScopeDetected
                ? new AssistantChatResponse(intentId, "OUT_OF_SCOPE", OUT_OF_SCOPE_REPLY, null)
                : confirmationResponse != null
                ? new AssistantChatResponse(intentId, confirmationResponse.intentType(),
                        confirmationResponse.replyText(), confirmationResponse.payload())
                : switch (resolvedAction) {
                    case TRANSFER -> finalFollowUpDraft != null
                            ? handleTransferFollowUp(userId, intentId, routedReq, finalFollowUpDraft, finalFollowUpSlots, persistIntentNow, alreadyLogged)
                            : handleTransferIntent(userId, intentId, routedReq, recipientAlias, resolvedAmount, persistIntentNow, alreadyLogged);
                    case TOPUP_EWALLET -> handleTopupEwalletIntent(userId, intentId, req, ewalletProvider, ewalletHint, resolvedAmount, persistIntentNow, alreadyLogged);
                    case MUTATION_QUERY -> handleMutationQuery(userId, intentId, mutCriteria);
                    case SPENDING_ANOMALY -> handleSpendingAnomaly(userId, intentId);
                    case QUEST_PROGRESS -> handleQuestProgress(userId, intentId);
                    case SPLIT_BILL -> new AssistantChatResponse(intentId, "GENERAL_HELP",
                            "Split Bill hadir sebagai fitur prototype tambahan; untuk MVP NARA saat ini fokus pada Transfer, Top-Up E-Wallet, Mutasi, Anomali, & Quest.", null);
                    case RECURRING -> new AssistantChatResponse(intentId, "GENERAL_HELP",
                            "Penjadwalan rutin otomatis masih dalam tahap konsep; kamu bisa langsung kirim transfer sekarang lewat chat atau suara dengan aman (wajib Konfirmasi + PIN).", null);
                    case UNKNOWN -> new AssistantChatResponse(intentId, "GENERAL_HELP",
                            "Aku bisa bantu siapkan draf transfer (mis. \"Transfer ke Siti 200rb\"), isi GoPay/OVO, cek mutasi pengeluaran, deteksi lonjakan >= 20%, atau cek Quest harianmu!", null);
                };

        if (!alreadyLogged[0]) {
            long latencyMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            String outcome = confirmationIsSuggestion ? TransferFollowUpService.SUGGESTION_OUTCOME : response.intentType();
            logIntent(userId, intentId, parentIntentId, req.sessionId(), inputChannel, resolvedAction.name(),
                    outcome, recipientAlias, resolvedAmount, message, modelVersion, routingTier, latencyMs, response.payload());
        }

        // Only the newest draft of a session stays executable; superseded drafts are cancelled so a
        // stale confirmation card fails with DRAFT_EXPIRED instead of sending the old amount.
        if ("TRANSFER_INTENT".equals(response.intentType())) {
            transferFollowUpService.cancelOtherSessionDrafts(userId, req.sessionId(), intentId);
        }

        return response;
    }

    private record EdgeReply(ParsedAction action, AssistantChatResponse response) {
    }

    /** Reply for {@link ConversationEdgeCases} messages, or null to route the message normally. */
    private EdgeReply edgeCaseReply(String userId, AssistantChatRequest req, String message) {
        if (req.selectedOptionId() != null && !req.selectedOptionId().isBlank()) {
            return null;
        }
        ConversationEdgeCases.Kind kind = conversationEdgeCases.classify(message);
        return switch (kind) {
            case NONE -> null;
            case CANCEL -> {
                Optional<TransferFollowUpService.ActiveDraft> active =
                        transferFollowUpService.findActiveDraft(userId, req.sessionId());
                int cancelled = transferFollowUpService.cancelSessionDrafts(userId, req.sessionId());
                String reply;
                if (active.isPresent()) {
                    TransferFollowUpService.ActiveDraft d = active.get();
                    reply = "Oke, draf transfer ke " + d.holderName()
                            + (d.amount() != null ? " sebesar " + IdrFormatter.formatIdr(d.amount()) : "")
                            + " sudah dibatalkan. Tidak ada uang yang terkirim.";
                } else if (cancelled > 0) {
                    reply = "Oke, draf yang tadi sudah dibatalkan. Tidak ada uang yang terkirim.";
                } else {
                    reply = "Oke, tidak jadi. Saat ini tidak ada draf transfer yang aktif. Transfer yang sudah terkirim "
                            + "tidak bisa dibatalkan lewat chat; cek statusnya di Riwayat Transaksi ya.";
                }
                yield new EdgeReply(ParsedAction.TRANSFER, new AssistantChatResponse(null, "GENERAL_HELP", reply, null));
            }
            case COMPLAINT -> new EdgeReply(ParsedAction.UNKNOWN, new AssistantChatResponse(null, "GENERAL_HELP",
                    "Maaf ya, sepertinya ada kendala dengan transaksi sebelumnya. Aku tidak membuat transfer baru dari pesan ini. "
                            + "Cek statusnya di Riwayat Transaksi, atau tanya \"riwayat transfer hari ini\". Kalau statusnya berhasil "
                            + "tapi dana belum diterima, hubungi layanan pelanggan BNI dengan bukti transaksinya.", null));
            case FUTURE_SCHEDULE -> new EdgeReply(ParsedAction.RECURRING, new AssistantChatResponse(null, "GENERAL_HELP",
                    "Transfer terjadwal (besok, tanggal tertentu, atau jam tertentu) belum tersedia di NARA, jadi aku belum menyiapkan draf. "
                            + "Kalau mau kirim sekarang, ketik perintahnya tanpa waktu, misalnya \"Transfer ke Andi 100rb\" "
                            + "(tetap wajib Konfirmasi + PIN).", null));
            case MULTI_AMOUNT -> new EdgeReply(tier0Parser.detectAction(tier0Parser.normalizeTypos(message)),
                    new AssistantChatResponse(null, "CLARIFICATION",
                            "Ada lebih dari satu nominal di pesanmu. Biar tidak salah kirim, aku proses satu per satu ya. "
                                    + "Kirim perintah pertama dulu, misalnya \"Transfer ke Andi 50rb\".", null));
            case GREETING -> new EdgeReply(ParsedAction.UNKNOWN, new AssistantChatResponse(null, "GENERAL_HELP",
                    "Halo! Aku NARA. Aku bisa bantu siapkan draf transfer (mis. \"Transfer ke Siti 200rb\"), isi GoPay/OVO, "
                            + "cek mutasi pengeluaran, atau cek Quest harianmu.", null));
            case ACKNOWLEDGEMENT -> {
                // "iya"/"ok" may answer a pending "maksudnya Rina?" question: let the confirmation flow handle it.
                if (transferFollowUpService.findPendingSuggestion(userId, req.sessionId()).isPresent()) {
                    yield null;
                }
                Optional<TransferFollowUpService.ActiveDraft> active =
                        transferFollowUpService.findActiveDraft(userId, req.sessionId());
                String reply = active.isPresent()
                        ? "Siap! Draf transfer ke " + active.get().holderName() + " masih menunggu. Kalau sudah sesuai, "
                                + "tekan Konfirmasi lalu masukkan PIN ya."
                        : "Sama-sama! Kalau butuh lagi, aku bisa bantu transfer, isi e-wallet, cek mutasi, atau cek Quest.";
                yield new EdgeReply(ParsedAction.UNKNOWN, new AssistantChatResponse(null, "GENERAL_HELP", reply, null));
            }
        };
    }

    private AssistantChatResponse handleTransferIntent(
            String userId, String intentId, AssistantChatRequest req, String recipientQuery, Long amount,
            java.util.function.BiConsumer<String, AssistantPayload> persistIntentNow, boolean[] alreadyLogged
    ) {
        if (req.selectedOptionId() != null && !req.selectedOptionId().isBlank()) {
            Optional<Map<String, Object>> selected = findRecipientById(userId, req.selectedOptionId().trim());
            if (selected.isPresent()) {
                return prepareTransferDraftResponse(userId, intentId, req.preferredSourceAccountId(),
                        selected.get(), amount, persistIntentNow, alreadyLogged);
            }
        }

        if (recipientQuery == null || recipientQuery.isBlank() || amount == null || amount <= 0) {
            return new AssistantChatResponse(
                    intentId, "CLARIFICATION",
                    "Sebutkan nama penerima dan nominalnya ya (contoh: \"Transfer ke Andi 500rb\").",
                    null
            );
        }

        RecipientLookup lookup = findRecipientMatchesWithFuzzyFallback(userId, recipientQuery, req.message());
        List<Map<String, Object>> matches = lookup.matches();

        if (!matches.isEmpty() && lookup.fuzzy()) {
            return suggestRecipients(intentId, recipientQuery, amount, matches, persistIntentNow, alreadyLogged);
        }

        if (matches.isEmpty()) {
            return new AssistantChatResponse(
                    intentId, "NOT_FOUND",
                    "Saya belum menemukan penerima bernama \"" + recipientQuery + "\" di daftar tersimpan atau riwayatmu.",
                    new AssistantNotFoundPayload("NOT_FOUND", recipientQuery)
            );
        }

        if (matches.size() > 1) {
            return buildDisambiguationResponse(intentId, recipientQuery, amount, matches);
        }

        return prepareTransferDraftResponse(userId, intentId, req.preferredSourceAccountId(),
                matches.getFirst(), amount, persistIntentNow, alreadyLogged);
    }

    /**
     * Follow-up turn for an active session draft: merges the newly mentioned slots (amount, recipient,
     * source account) over the previous draft, then builds a fresh draft through the normal checks
     * (balance, extreme amount). The old draft is cancelled by {@link #chat} once the new one exists.
     */
    private AssistantChatResponse handleTransferFollowUp(
            String userId, String intentId, AssistantChatRequest req,
            TransferFollowUpService.ActiveDraft draft, TransferFollowUpService.FollowUpSlots slots,
            java.util.function.BiConsumer<String, AssistantPayload> persistIntentNow, boolean[] alreadyLogged
    ) {
        Long amount = slots.amount() != null ? slots.amount() : draft.amount();

        Map<String, Object> recipient = null;
        if (req.selectedOptionId() != null && !req.selectedOptionId().isBlank()) {
            recipient = findRecipientById(userId, req.selectedOptionId().trim()).orElse(null);
        }
        if (recipient == null && slots.recipientQuery() != null) {
            RecipientLookup lookup = findRecipientMatchesWithFuzzyFallback(userId, slots.recipientQuery(), req.message());
            List<Map<String, Object>> matches = lookup.matches();
            if (!matches.isEmpty() && lookup.fuzzy()) {
                return suggestRecipients(intentId, slots.recipientQuery(), amount, matches, persistIntentNow, alreadyLogged);
            }
            if (matches.size() > 1) {
                return buildDisambiguationResponse(intentId, slots.recipientQuery(), amount, matches);
            }
            if (matches.size() == 1) {
                recipient = matches.getFirst();
            } else if (slots.amount() == null && slots.sourceAccount() == null) {
                // The recipient was the only thing the user changed, so tell them it was not found.
                return new AssistantChatResponse(
                        intentId, "NOT_FOUND",
                        "Saya belum menemukan penerima bernama \"" + slots.recipientQuery() + "\" di daftar tersimpan atau riwayatmu.",
                        new AssistantNotFoundPayload("NOT_FOUND", slots.recipientQuery())
                );
            }
            // Otherwise the "ke/buat ..." phrase was not a name ("500k aja buat bayar kos"); keep the current recipient.
        }
        if (recipient == null) {
            recipient = findRecipientById(userId, draft.recipientId()).orElse(null);
        }
        if (recipient == null) {
            return new AssistantChatResponse(intentId, "CLARIFICATION",
                    "Penerima di draf sebelumnya sudah tidak tersedia. Sebutkan nama penerima dan nominalnya ya.", null);
        }

        String sourceId = slots.sourceAccount() != null
                ? slots.sourceAccount().getId()
                : (draft.sourceAccountId() != null ? draft.sourceAccountId() : req.preferredSourceAccountId());

        AssistantChatResponse res = prepareTransferDraftResponse(
                userId, intentId, sourceId, recipient, amount, persistIntentNow, alreadyLogged);
        if (!"TRANSFER_INTENT".equals(res.intentType())) {
            return res;
        }

        String holder = String.valueOf(recipient.get("ACCOUNT_HOLDER_NAME"));
        List<String> changes = new ArrayList<>();
        if (amount != null && !Objects.equals(amount, draft.amount())) {
            changes.add("nominal jadi " + IdrFormatter.formatIdr(amount)
                    + (slots.amountNote() != null ? " (" + slots.amountNote() + ")" : ""));
        }
        if (!String.valueOf(recipient.get("ID")).equals(draft.recipientId())) {
            changes.add("penerima jadi " + holder);
        }
        if (slots.sourceAccount() != null && !slots.sourceAccount().getId().equals(draft.sourceAccountId())) {
            changes.add("rekening sumber jadi " + slots.sourceAccount().getProductName());
        }
        String reply = changes.isEmpty()
                ? "Draf transfer ke " + holder + " sudah diperbarui. Cek detailnya dulu sebelum lanjut ke konfirmasi & PIN ya."
                : "Oke, " + String.join(", ", changes) + ". Draf transfer ke " + holder
                        + " sudah diperbarui — cek lagi sebelum lanjut ke konfirmasi & PIN ya.";
        return new AssistantChatResponse(res.intentId(), res.intentType(), reply, res.payload());
    }

    private Optional<Map<String, Object>> findRecipientById(String userId, String recipientId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT r.id, r.alias_name, r.account_holder_name, r.bank_code, b.short_name AS bank_name, r.account_number
                FROM RECIPIENTS r JOIN BANKS b ON b.bank_code = r.bank_code
                WHERE r.id = ? AND r.user_id = ? AND r.deleted_at IS NULL
                """,
                recipientId, userId
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    private List<Map<String, Object>> findRecipientMatches(String userId, String query) {
        String like = "%" + query.toLowerCase() + "%";
        return jdbcTemplate.queryForList(
                """
                SELECT r.id, r.alias_name, r.account_holder_name, r.bank_code, b.short_name AS bank_name, r.account_number
                FROM RECIPIENTS r
                JOIN BANKS b ON b.bank_code = r.bank_code
                WHERE r.user_id = ? AND r.deleted_at IS NULL
                  AND (LOWER(COALESCE(r.alias_name, '')) LIKE ? OR LOWER(r.account_holder_name) LIKE ?)
                ORDER BY r.is_saved DESC, r.last_transferred_at DESC NULLS LAST
                """,
                userId, like, like
        );
    }

    /** Recipient rows plus whether they came from fuzzy matching (the user's text did not match exactly). */
    private record RecipientLookup(List<Map<String, Object>> matches, boolean fuzzy) {
    }

    /**
     * Substring match first; when that finds nobody (typo such as "rino" or "anid"), retry once with the
     * fuzzy {@link RecipientSlotResolver} result. Fuzzy hits are never drafted directly: callers turn them
     * into a "did you mean ...?" suggestion that the user must confirm.
     */
    private RecipientLookup findRecipientMatchesWithFuzzyFallback(String userId, String query, String message) {
        List<Map<String, Object>> matches = findRecipientMatches(userId, query);
        if (!matches.isEmpty()) {
            return new RecipientLookup(matches, false);
        }
        Optional<String> fuzzy = recipientSlotResolver.resolveAliasForUser(userId, message);
        if (fuzzy.isPresent() && !fuzzy.get().equalsIgnoreCase(query)) {
            return new RecipientLookup(findRecipientMatches(userId, fuzzy.get()), true);
        }
        return new RecipientLookup(matches, false);
    }

    /**
     * "Tidak ada nama "rino" di kontak kamu. Apa mungkin yang kamu maksud RINA KARTIKA SARI?" Rendered with
     * the existing DISAMBIGUATION cards; logged as {@link TransferFollowUpService#SUGGESTION_OUTCOME} so the
     * next message ("iya", "bukan", a name) is read as the answer. No draft is created yet.
     */
    private AssistantChatResponse suggestRecipients(
            String intentId, String typedName, Long amount, List<Map<String, Object>> matches,
            java.util.function.BiConsumer<String, AssistantPayload> persistIntentNow, boolean[] alreadyLogged
    ) {
        AssistantDisambiguationPayload payload = buildDisambiguationPayload(typedName, amount, matches);
        String reply;
        if (matches.size() == 1) {
            AssistantRecipientCandidateDto only = payload.candidates().getFirst();
            reply = "Tidak ada nama \"" + typedName + "\" di kontak kamu. Apa mungkin yang kamu maksud "
                    + only.aliasName() + "? Balas \"iya\" untuk lanjut, atau pilih kontaknya di bawah.";
        } else {
            reply = "Tidak ada nama \"" + typedName + "\" di kontak kamu. Apa mungkin yang kamu maksud salah satu dari ini? "
                    + "Pilih kontaknya di bawah atau sebutkan namanya ya.";
        }
        persistIntentNow.accept(TransferFollowUpService.SUGGESTION_OUTCOME, payload);
        alreadyLogged[0] = true;
        return new AssistantChatResponse(intentId, "DISAMBIGUATION", reply, payload);
    }

    private AssistantChatResponse buildDisambiguationResponse(
            String intentId, String recipientQuery, Long amount, List<Map<String, Object>> matches
    ) {
        return new AssistantChatResponse(
                intentId, "DISAMBIGUATION",
                "Saya menemukan lebih dari satu penerima bernama \"" + recipientQuery + "\". Pilih salah satu di bawah ini ya:",
                buildDisambiguationPayload(recipientQuery, amount, matches)
        );
    }

    private AssistantDisambiguationPayload buildDisambiguationPayload(
            String recipientQuery, Long amount, List<Map<String, Object>> matches
    ) {
        List<AssistantRecipientCandidateDto> candidates = matches.stream()
                .map(m -> {
                    String holder = String.valueOf(m.get("ACCOUNT_HOLDER_NAME"));
                    String acc = String.valueOf(m.get("ACCOUNT_NUMBER"));
                    return new AssistantRecipientCandidateDto(
                            String.valueOf(m.get("ID")),
                            m.get("ALIAS_NAME") != null ? String.valueOf(m.get("ALIAS_NAME")) : holder,
                            holder,
                            String.valueOf(m.get("BANK_CODE")),
                            String.valueOf(m.get("BANK_NAME")),
                            acc,
                            AccountMaskingUtil.last4Digits(acc),
                            AccountMaskingUtil.extractInitials(holder)
                    );
                })
                .toList();
        return new AssistantDisambiguationPayload("DISAMBIGUATION", recipientQuery, amount, candidates);
    }

    private AssistantChatResponse prepareTransferDraftResponse(
            String userId, String intentId, String preferredSourceId, Map<String, Object> rcp, Long amount,
            java.util.function.BiConsumer<String, AssistantPayload> persistIntentNow, boolean[] alreadyLogged
    ) {
        if (amount == null || amount <= 0) {
            return new AssistantChatResponse(intentId, "CLARIFICATION",
                    "Nominal transfernya berapa ya?", null);
        }

        List<Account> accounts = accountRepository.findByUserIdOrderByIsPrimaryDescAccountNumberAsc(userId).stream()
                .filter(a -> "ACTIVE".equals(a.getStatus()))
                .toList();
        if (accounts.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Tidak ada rekening aktif.");
        }

        Account source = selectSourceAccount(accounts, preferredSourceId);
        String bankCode = String.valueOf(rcp.get("BANK_CODE"));
        String accNum = String.valueOf(rcp.get("ACCOUNT_NUMBER"));
        String holder = String.valueOf(rcp.get("ACCOUNT_HOLDER_NAME"));
        String rcpId = String.valueOf(rcp.get("ID"));

        boolean isHomeBank = transfersService.isHomeBank(bankCode);
        String method = isHomeBank ? "INTERNAL" : "BI_FAST";
        long adminFee = transfersService.resolveMethodFee(method).longValue();
        long required = Math.addExact(amount, adminFee);
        long available = source.getEffectiveBalance().longValue();

        if (available < required) {
            List<AccountItemDto> alternatives = accounts.stream()
                    .filter(a -> !a.getId().equals(source.getId()) && a.getEffectiveBalance().longValue() >= required)
                    .map(accountMapper::toAccountItemDto)
                    .toList();
            return new AssistantChatResponse(
                    intentId, "INSUFFICIENT_BALANCE",
                    "Saldo rekening " + source.getProductName() + " (" + IdrFormatter.formatIdr(available)
                            + ") tidak cukup untuk transfer " + IdrFormatter.formatIdr(required) + ".",
                    new AssistantInsufficientBalancePayload(
                            "INSUFFICIENT_BALANCE",
                            required,
                            available,
                            accountMapper.toAccountItemDto(source),
                            alternatives,
                            new PendingTargetDto("TRANSFER", bankCode, accNum, amount)
                    )
            );
        }

        // Check > 5x typical transfer (Oracle MEDIAN resists outlier skew)
        BigDecimal avgObj = jdbcTemplate.queryForObject(
                """
                SELECT COALESCE(MEDIAN(amount), 1000000)
                FROM v_all_transactions
                WHERE user_id = ? AND category_code = 'OUTGOING_TRANSFER' AND entry_type = 'DEBIT'
                """,
                BigDecimal.class, userId
        );
        long avgTransfer = avgObj != null && avgObj.longValue() > 0 ? avgObj.longValue() : 1_000_000L;
        boolean isExtreme = amount > (5L * avgTransfer);
        String extremeWarning = null;
        if (isExtreme) {
            long ratio = Math.max(5L, Math.round((double) amount / avgTransfer));
            extremeWarning = "Nominal ini " + ratio + "x lebih besar dari rata-rata transfer kamu ("
                    + IdrFormatter.formatIdr(avgTransfer) + "). Pastikan penerima & nominal sudah benar.";
        }

        persistIntentNow.accept("TRANSFER_INTENT", null);
        alreadyLogged[0] = true;

        TransferInquiryDataDto inquiry = transfersService.createTransferDraft(
                userId, intentId, rcpId, source.getId(), bankCode, accNum, holder, method, BigDecimal.valueOf(amount)
        );

        return new AssistantChatResponse(
                intentId, "TRANSFER_INTENT",
                "Saya siapkan draf transfer ke " + holder + ". Cek detailnya dulu sebelum lanjut ke konfirmasi & PIN ya.",
                new AssistantTransferPayload(
                        "TRANSFER_INTENT",
                        inquiry,
                        accountMapper.toAccountItemDto(source),
                        amount,
                        adminFee,
                        isExtreme,
                        extremeWarning
                )
        );
    }

    private AssistantChatResponse handleTopupEwalletIntent(
            String userId, String intentId, AssistantChatRequest req,
            String providerCode, String hint, Long amount,
            java.util.function.BiConsumer<String, AssistantPayload> persistIntentNow, boolean[] alreadyLogged
    ) {
        List<EwalletAccount> wallets = (providerCode != null)
                ? ewalletRepository.findByUserIdAndProviderCodeIgnoreCase(userId, providerCode)
                : ewalletRepository.findByUserIdOrderByProviderCodeAsc(userId);

        if (req.selectedOptionId() != null && !req.selectedOptionId().isBlank()) {
            Optional<EwalletAccount> picked = ewalletRepository.findByIdAndUserId(req.selectedOptionId().trim(), userId);
            if (picked.isPresent()) {
                wallets = List.of(picked.get());
            }
        }

        if (wallets.isEmpty()) {
            return new AssistantChatResponse(
                    intentId, "NOT_FOUND",
                    "Belum ada akun e-wallet" + (providerCode != null ? " " + providerCode : "") + " yang tertaut di rekeningmu.",
                    new AssistantNotFoundPayload("NOT_FOUND", providerCode != null ? providerCode : "E-Wallet")
            );
        }

        if (wallets.size() > 1 && hint != null) {
            List<EwalletAccount> hinted = wallets.stream()
                    .filter(w -> w.getLabelHint() != null && w.getLabelHint().toLowerCase().contains(hint.toLowerCase()))
                    .toList();
            if (!hinted.isEmpty()) {
                wallets = hinted;
            }
        }

        if (wallets.size() > 1) {
            List<AssistantTopupBillOptionDto> options = wallets.stream().map(this::toEwalletOptionDto).toList();
            return new AssistantChatResponse(
                    intentId, "TOPUP_BILL_MULTI",
                    "Pilih akun e-wallet tujuan yang ingin diisi ulang:",
                    new AssistantTopupBillMultiPayload("TOPUP_BILL_MULTI", "Top-Up E-Wallet", amount, options)
            );
        }

        EwalletAccount targetWallet = wallets.getFirst();
        if (amount == null || amount <= 0) {
            return new AssistantChatResponse(
                    intentId, "CLARIFICATION",
                    "Mau isi " + targetWallet.getProviderName() + " (" + targetWallet.getPhoneNumber() + ") berapa rupiah?",
                    null
            );
        }

        List<Account> accounts = accountRepository.findByUserIdOrderByIsPrimaryDescAccountNumberAsc(userId).stream()
                .filter(a -> "ACTIVE".equals(a.getStatus()))
                .toList();
        long ewalletFee = feeProperties.ewalletTopup();
        Account source = selectSourceAccount(accounts, req.preferredSourceAccountId());
        long required = Math.addExact(amount, ewalletFee);
        long available = source.getEffectiveBalance().longValue();

        if (available < required) {
            List<AccountItemDto> alternatives = accounts.stream()
                    .filter(a -> !a.getId().equals(source.getId()) && a.getEffectiveBalance().longValue() >= required)
                    .map(accountMapper::toAccountItemDto)
                    .toList();
            return new AssistantChatResponse(
                    intentId, "INSUFFICIENT_BALANCE",
                    "Saldo rekening " + source.getProductName() + " tidak cukup untuk top-up " + IdrFormatter.formatIdr(required) + ".",
                    new AssistantInsufficientBalancePayload(
                            "INSUFFICIENT_BALANCE", required, available,
                            accountMapper.toAccountItemDto(source), alternatives, null
                    )
            );
        }

        persistIntentNow.accept("TOPUP_BILL_INTENT", null);
        alreadyLogged[0] = true;

        String inquiryToken = "bill_inq_" + CryptoHashUtil.randomTokenHex(12);
        String draftId = "ewd_" + CryptoHashUtil.newUuid().substring(0, 12);
        OffsetDateTime expiresAt = WibTimeUtil.nowWib().plusMinutes(DRAFT_TTL_MINUTES);

        jdbcTemplate.update(
                """
                INSERT INTO EWALLET_TOPUP_DRAFTS (
                    id, token_hash, user_id, intent_id, ewallet_account_id, source_account_id, amount, fee_amount, expires_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                draftId,
                CryptoHashUtil.sha256Hex(inquiryToken),
                userId,
                intentId,
                targetWallet.getId(),
                source.getId(),
                amount,
                ewalletFee,
                Timestamp.from(expiresAt.toInstant())
        );

        return new AssistantChatResponse(
                intentId, "TOPUP_BILL_INTENT",
                "Saya siapkan draf isi ulang " + targetWallet.getProviderName() + " ke nomor "
                        + targetWallet.getPhoneNumber() + " sebesar " + IdrFormatter.formatIdr(amount) + ". Lanjut konfirmasi & PIN ya.",
                new AssistantTopupBillPayload(
                        "TOPUP_BILL_INTENT",
                        toEwalletOptionDto(targetWallet),
                        amount,
                        accountMapper.toAccountItemDto(source),
                        inquiryToken
                )
        );
    }

    private AssistantChatResponse handleMutationQuery(String userId, String intentId, ParsedMutationCriteria criteria) {
        String entryType = criteria.isIncomeQuery() ? "CREDIT" : "DEBIT";
        StringBuilder where = new StringBuilder(" WHERE user_id = ? AND entry_type = ? ");
        List<Object> params = new ArrayList<>();
        params.add(userId);
        params.add(entryType);
        if (criteria.hasDateRange()) {
            // "hari ini", "kemarin", "minggu ini", "7 hari terakhir": same windows as the transactions module.
            where.append(" AND created_at >= ? ");
            params.add(Timestamp.from(criteria.startInclusive().toInstant()));
            if (criteria.endExclusive() != null) {
                where.append(" AND created_at < ? ");
                params.add(Timestamp.from(criteria.endExclusive().toInstant()));
            }
        } else {
            where.append(" AND period_ym = ? ");
            params.add(criteria.period());
        }

        if (criteria.categoryCode() != null) {
            where.append(" AND category_code = ? ");
            params.add(criteria.categoryCode());
        }
        if (criteria.keywordFilter() != null && !criteria.keywordFilter().isBlank()) {
            where.append(" AND (UPPER(COALESCE(merchant_name, '')) LIKE ? OR UPPER(COALESCE(description, '')) LIKE ?) ");
            String kw = "%" + criteria.keywordFilter().toUpperCase() + "%";
            params.add(kw);
            params.add(kw);
        }

        // Failed transactions never moved money, so they are listed below but not counted in the total.
        Map<String, Object> agg = jdbcTemplate.queryForMap(
                "SELECT COALESCE(SUM(amount), 0) AS total_amt, COUNT(*) AS tx_cnt FROM v_all_transactions " + where
                        + " AND status <> 'FAILED'",
                params.toArray()
        );
        long totalAmt = ((Number) agg.get("TOTAL_AMT")).longValue();
        int txCount = ((Number) agg.get("TX_CNT")).intValue();

        List<CategoryTransactionItemDto> top5 = jdbcTemplate.query(
                "SELECT ledger_entry_id, account_id, period_ym, created_at, entry_type, category_code, "
                        + "merchant_name, description, method_code, status, amount "
                        + "FROM v_all_transactions " + where + " ORDER BY created_at DESC FETCH FIRST 5 ROWS ONLY",
                (rs, rowNum) -> {
                    OffsetDateTime dt = rs.getObject("created_at", OffsetDateTime.class);
                    CategoryMetaCatalog.CategoryMeta meta = CategoryMetaCatalog.get(rs.getString("category_code"));
                    return new CategoryTransactionItemDto(
                            "tx_" + rs.getLong("ledger_entry_id"),
                            rs.getString("account_id"),
                            rs.getString("period_ym"),
                            WibTimeUtil.toIsoWib(dt),
                            WibTimeUtil.formatShortDate(dt),
                            "CREDIT".equals(rs.getString("entry_type")) ? "INCOME" : "EXPENSE",
                            meta.code(),
                            meta.name(),
                            rs.getString("description") != null ? rs.getString("description") : "Transaksi",
                            rs.getString("merchant_name") != null ? rs.getString("merchant_name") : "-",
                            TransactionMethodLabelEnum.labelOf(rs.getString("method_code")),
                            rs.getString("status"),
                            rs.getBigDecimal("amount").longValue()
                    );
                },
                params.toArray()
        );

        String when = (criteria.periodLabel().endsWith("terakhir") ? " dalam " : " pada ") + criteria.periodLabel();
        String reply = txCount == 0
                ? "Tidak ditemukan transaksi " + criteria.categoryLabel() + when + " (Total: Rp0)."
                : "Total " + criteria.categoryLabel() + when + " adalah "
                + IdrFormatter.formatIdr(totalAmt) + " (" + txCount + " transaksi).";

        return new AssistantChatResponse(
                intentId, "MUTATION_QUERY", reply,
                new AssistantMutationQueryPayload(
                        "MUTATION_QUERY",
                        criteria.period(),
                        criteria.periodLabel(),
                        criteria.categoryCode(),
                        criteria.categoryLabel(),
                        totalAmt,
                        txCount,
                        top5
                )
        );
    }

    private AssistantChatResponse handleSpendingAnomaly(String userId, String intentId) {
        if (!privacyService.isAnomalyAllowed(userId)) {
            return new AssistantChatResponse(intentId, "GENERAL_HELP",
                    "Analisis lonjakan pengeluaran dinonaktifkan di AI Privacy Vault. Aktifkan izin analisis di Pengaturan Privasi untuk melihat anomali.",
                    null);
        }

        String period = WibTimeUtil.currentPeriodYm();
        List<Map<String, Object>> currentRows = jdbcTemplate.queryForList(
                """
                SELECT category_code, COALESCE(SUM(amount), 0) AS curr_amt
                FROM v_all_transactions
                WHERE user_id = ? AND period_ym = ? AND entry_type = 'DEBIT'
                GROUP BY category_code
                """,
                userId, period
        );

        // If current month has few entries, still compute deterministically against CATEGORY_MONTHLY_BASELINES
        Map<String, Long> baselines = new HashMap<>();
        jdbcTemplate.query(
                "SELECT category_code, baseline_avg_amount FROM CATEGORY_MONTHLY_BASELINES WHERE user_id = ?",
                rs -> {
                    baselines.put(rs.getString("category_code"), rs.getBigDecimal("baseline_avg_amount").longValue());
                },
                userId
        );

        long totalCurrent = 0L;
        long totalBaseline = baselines.values().stream().mapToLong(Long::longValue).sum();
        List<SpendingAnomalyItemDto> anomalies = new ArrayList<>();

        for (Map<String, Object> row : currentRows) {
            String cat = String.valueOf(row.get("CATEGORY_CODE"));
            long curr = ((Number) row.get("CURR_AMT")).longValue();
            totalCurrent += curr;
            long base = baselines.getOrDefault(cat, 0L);
            if (base > 0) {
                long delta = curr - base;
                double pct = Math.round(((delta * 100.0) / base) * 10.0) / 10.0;
                if (pct >= 20.0) {
                    CategoryMetaCatalog.CategoryMeta meta = CategoryMetaCatalog.get(cat);
                    anomalies.add(new SpendingAnomalyItemDto(
                            cat, meta.name(), meta.iconKey(), meta.color(),
                            curr, base, delta, pct, period
                    ));
                }
            }
        }

        anomalies.sort(Comparator.comparingDouble(SpendingAnomalyItemDto::increasePercentage).reversed());
        if (anomalies.size() > 3) {
            anomalies = anomalies.subList(0, 3);
        }

        double overallPct = totalBaseline > 0
                ? Math.round((((totalCurrent - totalBaseline) * 100.0) / totalBaseline) * 10.0) / 10.0
                : 0.0;

        List<QuestItemDto> suggestedQuests = gamificationService.loadQuests(userId).stream()
                .filter(q -> !"CLAIMED".equals(q.status()))
                .limit(2)
                .toList();

        String reply = anomalies.isEmpty()
                ? "Pengeluaran bulan " + WibTimeUtil.formatMonthLabel(period) + " masih aman terkendali di bawah lonjakan +20% vs rata-rata 4 bulan."
                : "Terdeteksi " + anomalies.size() + " kategori pengeluaran naik >= 20% pada "
                + WibTimeUtil.formatMonthLabel(period) + ". Kamu bisa ambil Quest hemat di bawah untuk mengontrolnya!";

        return new AssistantChatResponse(
                intentId, "SPENDING_ANOMALY", reply,
                new AssistantSpendingAnomalyPayload(
                        "SPENDING_ANOMALY",
                        WibTimeUtil.formatMonthLabel(period),
                        "Rata-rata 4 periode sebelumnya",
                        totalCurrent,
                        totalBaseline,
                        overallPct,
                        anomalies,
                        suggestedQuests
                )
        );
    }

    private AssistantChatResponse handleQuestProgress(String userId, String intentId) {
        var wallet = gamificationService.getRewardsWallet(userId);
        int unlockedBadges = (int) wallet.badges().stream().filter(b -> b.unlocked()).count();
        int availableVouchers = (int) wallet.vouchers().stream().filter(v -> "AVAILABLE".equals(v.status())).count();
        return new AssistantChatResponse(
                intentId, "QUEST_PROGRESS",
                "Kamu berada di Level " + wallet.profile().level() + " (" + wallet.profile().xp() + " Healthy XP) dengan "
                        + unlockedBadges + " lencana terbuka dan " + availableVouchers + " voucher aktif.",
                new AssistantQuestProgressPayload("QUEST_PROGRESS", wallet.quests(), unlockedBadges, availableVouchers)
        );
    }

    @Transactional
    public AssistantVoiceTranscribeResponse transcribeVoice(byte[] audioBytes, String filename, String contentType, Integer durationSec) {
        if (audioBytes == null || audioBytes.length == 0) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "EMPTY_TRANSCRIPT: File audio kosong atau rusak.",
                    Map.of("reason", "EMPTY_TRANSCRIPT"));
        }
        String transcript = aiProviderRouter.transcribeAudio(audioBytes, filename, contentType);
        if (transcript == null || transcript.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Suara tidak terdengar jelas. Silakan rekam ulang.",
                    Map.of("reason", "EMPTY_TRANSCRIPT"));
        }
        return new AssistantVoiceTranscribeResponse(transcript.trim(), durationSec);
    }

    @Transactional
    public AssistantVoiceResponse processVoiceOneStep(
            String userId, String sessionId, byte[] audioBytes, String filename,
            String contentType, Integer durationSec, String preferredSourceAccountId
    ) {
        AssistantVoiceTranscribeResponse tr = transcribeVoice(audioBytes, filename, contentType, durationSec);
        AssistantChatResponse chatRes = chat(userId,
                new AssistantChatRequest(sessionId, tr.transcript(), preferredSourceAccountId, null, null),
                "VOICE");
        return new AssistantVoiceResponse(tr.transcript(), chatRes);
    }

    @Transactional
    public TransferReceiptDataDto executeTopupBill(
            String userId, String idempotencyKey, AssistantTopupBillExecuteRequest req, String sessionId, String ipAddress
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Header Idempotency-Key wajib disertakan.");
        }
        String idemKey = idempotencyKey.trim();

        // 1. Idempotency check
        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                """
                SELECT et.ref_id, et.amount, et.fee_amount, et.total_amount, et.created_at,
                       ew.provider_name, ew.phone_number, a.product_name, a.account_number, a.effective_balance
                FROM EWALLET_TOPUPS et
                JOIN EWALLET_ACCOUNTS ew ON ew.id = et.ewallet_account_id
                JOIN ACCOUNTS a ON a.id = et.source_account_id
                WHERE et.user_id = ? AND et.idempotency_key = ?
                """,
                userId, idemKey
        );
        if (!existing.isEmpty()) {
            Map<String, Object> prev = existing.getFirst();
            OffsetDateTime ts = WibTimeUtil.nowWib();
            if (prev.get("CREATED_AT") instanceof OffsetDateTime odt) ts = odt;
            return new TransferReceiptDataDto(
                    String.valueOf(prev.get("REF_ID")), "SUCCESS",
                    WibTimeUtil.toIsoWib(ts), WibTimeUtil.formatReceiptTimestamp(ts),
                    toBigDecimal(prev.get("AMOUNT")),
                    toBigDecimal(prev.get("FEE_AMOUNT")),
                    toBigDecimal(prev.get("TOTAL_AMOUNT")),
                    new ReceiptRecipientDto(String.valueOf(prev.get("PROVIDER_NAME")), "E-WALLET",
                            String.valueOf(prev.get("PHONE_NUMBER")), true),
                    new ReceiptSourceAccountDto(String.valueOf(prev.get("PRODUCT_NAME")),
                            AccountMaskingUtil.maskAccountNumber(String.valueOf(prev.get("ACCOUNT_NUMBER"))),
                            toBigDecimal(prev.get("EFFECTIVE_BALANCE")))
            );
        }

        // 2. Validate single-use e-wallet draft via v_ewallet_draft_state
        List<Map<String, Object>> draftRows = jdbcTemplate.queryForList(
                "SELECT id, user_id, ewallet_account_id, source_account_id, intent_id, amount, fee_amount, draft_state FROM v_ewallet_draft_state WHERE token_hash = ?",
                CryptoHashUtil.sha256Hex(req.inquiryToken().trim())
        );
        if (draftRows.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Token inquiry top-up e-wallet tidak ditemukan.");
        }
        Map<String, Object> draft = draftRows.getFirst();
        if (!userId.equals(String.valueOf(draft.get("USER_ID")))) {
            throw new BusinessException(ErrorCodeEnum.FORBIDDEN, "Token top-up bukan milik pengguna ini.");
        }
        String draftState = String.valueOf(draft.get("DRAFT_STATE"));
        if ("USED".equals(draftState)) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Draf top-up ini sudah dieksekusi.");
        }
        if (!"ACTIVE".equals(draftState)) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Sesi top-up e-wallet sudah kedaluwarsa.");
        }
        if (draft.get("AMOUNT") instanceof Number draftAmount && draftAmount.longValue() != req.amount()) {
            throw new BusinessException(
                    ErrorCodeEnum.VALIDATION_ERROR,
                    "Nominal top-up tidak sesuai dengan draf inquiry.",
                    Map.of("expectedAmount", draftAmount.longValue(), "requestedAmount", req.amount())
            );
        }
        Object draftSourceObj = draft.get("SOURCE_ACCOUNT_ID");
        if (draftSourceObj != null && !String.valueOf(draftSourceObj).equals(req.sourceAccountId().trim())) {
            throw new BusinessException(
                    ErrorCodeEnum.VALIDATION_ERROR,
                    "Rekening sumber tidak sesuai dengan draf top-up e-wallet."
            );
        }

        String draftId = String.valueOf(draft.get("ID"));

        // 3. HITL PIN verification (REQUIRES_NEW)
        OffsetDateTime pinVerifiedAt = pinVerificationService.verifyPinOrThrow(
                userId, req.pin(), sessionId, null, ipAddress, false
        );

        // 4. Lock source account (FOR UPDATE)
        Account source = accountRepository.findByIdAndUserIdForUpdate(req.sourceAccountId().trim(), userId)
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.FORBIDDEN, "Rekening sumber tidak valid."));
        if (!"ACTIVE".equals(source.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.ACCOUNT_INACTIVE, "Rekening sumber tidak aktif atau dibekukan.");
        }

        EwalletAccount wallet = ewalletRepository.findByIdAndUserId(
                        String.valueOf(draft.get("EWALLET_ACCOUNT_ID")), userId)
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Akun e-wallet tidak ditemukan."));

        long ewalletFee = draft.get("FEE_AMOUNT") instanceof Number feeNum
                ? feeNum.longValue()
                : feeProperties.ewalletTopup();
        long totalAmount = Math.addExact(req.amount(), ewalletFee);
        long currentBal = source.getEffectiveBalance().longValue();
        if (currentBal < totalAmount) {
            throw new BusinessException(ErrorCodeEnum.INSUFFICIENT_BALANCE, "Saldo rekening tidak mencukupi untuk top-up.",
                    Map.of("requiredAmount", totalAmount, "availableBalance", currentBal));
        }

        OffsetDateTime now = WibTimeUtil.nowWib();
        BigDecimal newBalance = source.getEffectiveBalance().subtract(BigDecimal.valueOf(totalAmount));
        source.setEffectiveBalance(newBalance);
        source.setUpdatedAt(now);
        accountRepository.save(source);

        wallet.setCachedBalance(wallet.getCachedBalance().add(BigDecimal.valueOf(req.amount())));
        wallet.setLastToppedUpAt(now);
        wallet.setUpdatedAt(now);
        ewalletRepository.save(wallet);

        String topupId = "ewt_" + CryptoHashUtil.newUuid().substring(0, 12);
        String refId = CryptoHashUtil.generateTransactionRefId();

        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO EWALLET_TOPUPS (
                        id, ref_id, user_id, draft_id, ewallet_account_id, source_account_id, intent_id,
                        amount, fee_amount, status, idempotency_key, pin_verified_at, created_at, updated_at
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUCCESS', ?, ?, ?, ?)
                    """,
                    topupId, refId, userId, draftId, wallet.getId(), source.getId(),
                    draft.get("INTENT_ID"), req.amount(), ewalletFee, idemKey,
                    Timestamp.from(pinVerifiedAt.toInstant()),
                    Timestamp.from(now.toInstant()),
                    Timestamp.from(now.toInstant())
            );
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Top-up duplikat terdeteksi.");
        }

        String label = wallet.getProviderCode() + " · " + wallet.getPhoneNumber();
        jdbcTemplate.update(
                """
                INSERT INTO ACCOUNT_LEDGER_ENTRIES (
                    account_id, ewallet_topup_id, entry_type, entry_code, category_code,
                    merchant_name, description, amount, balance_after, status, created_at
                )
                VALUES (?, ?, 'DEBIT', 'EWALLET_TOPUP', 'TOPUP', ?, 'E-Wallet', ?, ?, 'SUCCESS', ?)
                """,
                source.getId(), topupId, label, req.amount(),
                newBalance.add(BigDecimal.valueOf(ewalletFee)), Timestamp.from(now.toInstant())
        );
        jdbcTemplate.update(
                """
                INSERT INTO ACCOUNT_LEDGER_ENTRIES (
                    account_id, ewallet_topup_id, entry_type, entry_code, category_code,
                    merchant_name, description, amount, balance_after, status, created_at
                )
                VALUES (?, ?, 'DEBIT', 'EWALLET_FEE', 'FEE', ?, 'Biaya Admin E-Wallet', ?, ?, 'SUCCESS', ?)
                """,
                source.getId(), topupId, wallet.getProviderCode() + " TOPUP FEE", ewalletFee,
                newBalance, Timestamp.from(now.toInstant())
        );

        questSyncService.syncQuestProgress(userId, "TOPUP", req.amount());

        return new TransferReceiptDataDto(
                refId, "SUCCESS",
                WibTimeUtil.toIsoWib(now), WibTimeUtil.formatReceiptTimestamp(now),
                BigDecimal.valueOf(req.amount()), BigDecimal.valueOf(ewalletFee), BigDecimal.valueOf(totalAmount),
                new ReceiptRecipientDto(wallet.getProviderName(), "E-WALLET", wallet.getPhoneNumber(), true),
                new ReceiptSourceAccountDto(
                        source.getProductName(),
                        AccountMaskingUtil.maskAccountNumber(source.getAccountNumber()),
                        newBalance
                )
        );
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        return BigDecimal.ZERO;
    }

    private void logIntent(
            String userId, String intentId, String parentIntentId, String sessionId, String channel,
            String action, String outcome, String alias, Long amount, String rawMessage,
            String modelVersion, String tier, long latencyMs, AssistantPayload payload
    ) {
        String redacted = PiiRedactionLoggingFilter.redact(rawMessage);
        if (redacted.length() > 480) redacted = redacted.substring(0, 480);
        String candJson = null;
        if (payload instanceof AssistantDisambiguationPayload dis) {
            try {
                candJson = objectMapper.writeValueAsString(dis.candidates());
            } catch (Exception ignored) {}
        }
        jdbcTemplate.update(
                """
                INSERT INTO ASSISTANT_INTENT_LOGS (
                    id, user_id, parent_intent_id, session_id, input_channel, detected_action, outcome_code,
                    extracted_alias, extracted_amount, candidates_json, message_redacted,
                    nlu_model_version, routing_tier, latency_ms
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                intentId, userId, parentIntentId, sessionId, channel, action, outcome,
                alias, amount, candJson, redacted, modelVersion, tier, latencyMs
        );
    }

    private AssistantTopupBillOptionDto toEwalletOptionDto(EwalletAccount w) {
        String label = w.getProviderName()
                + (w.getLabelHint() != null ? " " + w.getLabelHint() : "")
                + " (" + w.getPhoneNumber() + ")";
        return new AssistantTopupBillOptionDto(
                w.getId(), "EWALLET", w.getProviderCode(), w.getProviderName(),
                w.getPhoneNumber(), label, null, feeProperties.ewalletTopup()
        );
    }

    private Account selectSourceAccount(List<Account> accounts, String preferredId) {
        if (preferredId != null && !preferredId.isBlank()) {
            for (Account a : accounts) {
                if (a.getId().equals(preferredId.trim())) return a;
            }
        }
        return accounts.stream().filter(Account::isPrimaryAccount).findFirst().orElse(accounts.getFirst());
    }

    private ParsedAction mapLlmAction(String action) {
        if (action == null) return ParsedAction.UNKNOWN;
        return switch (action.trim().toUpperCase()) {
            case "TRANSFER" -> ParsedAction.TRANSFER;
            case "TOPUP_EWALLET", "TOPUP_BILL" -> ParsedAction.TOPUP_EWALLET;
            case "MUTATION_QUERY" -> ParsedAction.MUTATION_QUERY;
            case "SPENDING_ANOMALY" -> ParsedAction.SPENDING_ANOMALY;
            case "QUEST_PROGRESS" -> ParsedAction.QUEST_PROGRESS;
            default -> ParsedAction.UNKNOWN;
        };
    }
}
