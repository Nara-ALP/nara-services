package id.bni.nara.module.assistant.service.resolver;

import id.bni.nara.module.assistant.ai.ExtractedNluIntent;
import id.bni.nara.module.assistant.model.constants.AssistantIntentOutcomeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantIntentTypeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantLlmActionEnum;
import id.bni.nara.module.assistant.model.constants.AssistantMenuShortcutEnum;
import id.bni.nara.module.assistant.model.constants.AssistantPolicyEnum;
import id.bni.nara.module.assistant.model.constants.AssistantReplyMessageEnum;
import id.bni.nara.module.assistant.model.constants.ConfirmationReplyEnum;
import id.bni.nara.module.assistant.model.dto.internal.ActiveDraft;
import id.bni.nara.module.assistant.model.dto.internal.ChatResolutionContext;
import id.bni.nara.module.assistant.model.dto.internal.FollowUpSlots;
import id.bni.nara.module.assistant.model.dto.internal.PendingSuggestion;
import id.bni.nara.module.assistant.model.dto.internal.PendingTransferSlot;
import id.bni.nara.module.assistant.model.dto.internal.RelativeAmount;
import id.bni.nara.module.assistant.model.dto.internal.SuggestedRecipient;
import id.bni.nara.module.assistant.model.dto.request.AssistantChatRequest;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedMutationCriteria;
import id.bni.nara.module.assistant.parser.TransferFollowUpParser;
import id.bni.nara.module.assistant.service.AssistantTransferService;
import id.bni.nara.module.assistant.service.TransferFollowUpService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Focused resolver for all multi-turn conversational follow-ups: pending recipient suggestions,
 * active draft revisions, pending transfer/top-up slots, and recent mutation query modifiers
 * (extracted from AssistantIntentResolver per SRP).
 */
@Component
@RequiredArgsConstructor
public class AssistantFollowUpResolver {

    /** Reply that is only a number, e.g. "200" or "Rp 200": the transfer service then asks for a unit. */
    private static final Pattern BARE_NUMBER_REPLY =
            Pattern.compile("(?i)\\s*(?:rp\\.?\\s*)?\\d{1,3}\\s*(?:aja|saja|ya)?\\s*");
    /** Short reply with digits the amount parser could not read, e.g. "3000s", "50k an". */
    private static final Pattern UNREADABLE_AMOUNT = Pattern.compile("(?i)\\s*\\S{0,12}\\d\\S{0,12}(?:\\s+\\S{1,6})?\\s*");
    /** "maksudnya siti", "eh salah, ke siti", "bukan cakra, siti": the name after it answers the recipient question. */
    private static final String CORRECTION_PREFIX =
            "(?:eh\\s+|salah,?\\s+)*(?:(?:maksud(?:nya|ku|\\s+(?:saya|aku|gue|gw))?|bukan\\s+\\p{L}+,?)\\s+)?";
    /** Reply that looks like a recipient name: 1-4 words of letters, optionally after "ke". */
    private static final Pattern NAME_REPLY =
            Pattern.compile("(?i)\\s*(?:" + CORRECTION_PREFIX + ")?(?:(?:ke|buat|untuk)\\s+)?\\p{L}+(?:\\s+\\p{L}+){0,3}\\s*");
    /** Short period or category follow-up after a recent mutation query ("kalau bulan lalu?", "yang kopi aja?"). */
    private static final Pattern MUTATION_FOLLOWUP_PERIOD = Pattern.compile(
            "(?i)\\b(?:hari\\s+ini|kemarin|kemaren|minggu\\s+(?:ini|lalu|kemarin)|pekan\\s+(?:ini|lalu)"
                    + "|bulan\\s+(?:ini|lalu|kemarin)|tahun\\s+(?:ini|lalu|kemarin|\\d{4})"
                    + "|(?:7|30)\\s+hari\\s+terakhir|seminggu\\s+terakhir|sebulan\\s+terakhir|3\\s+bulan\\s+terakhir"
                    + "|januari|februari|maret|april|mei|juni|juli|agustus|september|oktober|november|desember)\\b");
    private static final Pattern MUTATION_FOLLOWUP_PREFIX = Pattern.compile(
            "(?i)^\\s*(?:kalau|kalo|kl|gimana\\s+(?:kalau|kalo)|terus|trus|nah\\s+kalau|yang|yg|khusus|buat|untuk)\\b");

    private final Tier0IndonesianParser tier0Parser;
    private final TransferFollowUpService transferFollowUpService;
    private final TransferFollowUpParser transferFollowUpParser;
    private final AssistantTransferService assistantTransferService;

    public void resolvePendingSuggestionConfirmation(ChatResolutionContext context) {
        if (!context.canAttemptPendingSuggestion()) {
            return;
        }
        String sessionId = context.getRawRequest().sessionId();
        transferFollowUpService.findPendingSuggestion(context.getUserId(), sessionId)
                .ifPresent(pendingSuggestion -> applyPendingSuggestionResolution(context, pendingSuggestion));
    }

    public void resolveActiveDraftFollowUp(
            ChatResolutionContext context,
            Supplier<Optional<ExtractedNluIntent>> llmIntentSupplier
    ) {
        if (!context.canAttemptActiveDraftFollowUp()) {
            return;
        }
        String sessionId = context.getRawRequest().sessionId();
        transferFollowUpService.findActiveDraft(context.getUserId(), sessionId)
                .ifPresent(activeDraft -> applyActiveDraftFollowUp(context, activeDraft, llmIntentSupplier));
    }

    public void resolvePendingTransferSlot(ChatResolutionContext context) {
        if (!context.canAttemptMenuShortcut()) {
            return;
        }
        Optional<PendingTransferSlot> pending =
                transferFollowUpService.findPendingTransferSlot(context.getUserId(), context.getRawRequest().sessionId());
        if (pending.isEmpty()) {
            return;
        }
        String message = context.getMessage();
        if (pending.get().awaiting() == AssistantIntentOutcomeEnum.TOPUP_AWAITING_AMOUNT) {
            if (context.getResolvedAmount() != null || BARE_NUMBER_REPLY.matcher(message).matches()
                    || UNREADABLE_AMOUNT.matcher(message).matches()) {
                context.applyPendingTopupSlot(pending.get().recipientAlias(), context.getResolvedAmount());
            }
            return;
        }
        String namedRecipient = tier0Parser.extractRecipientQuery(message);
        if (pending.get().awaiting() == AssistantIntentOutcomeEnum.TRANSFER_AWAITING_AMOUNT) {
            boolean answersAmount = context.getResolvedAmount() != null || BARE_NUMBER_REPLY.matcher(message).matches()
                    || (namedRecipient == null && UNREADABLE_AMOUNT.matcher(message).matches());
            if (answersAmount) {
                context.applyPendingTransferSlot(
                        namedRecipient != null ? namedRecipient : pending.get().recipientAlias(),
                        context.getResolvedAmount());
            }
            return;
        }
        boolean answersRecipient = context.getResolvedAmount() == null
                && NAME_REPLY.matcher(message).matches()
                && transferFollowUpParser.classifyReply(message) == ConfirmationReplyEnum.NONE
                && AssistantMenuShortcutEnum.match(message).isEmpty();
        if (answersRecipient) {
            String recipient = namedRecipient != null ? namedRecipient
                    : message.trim().replaceFirst("(?i)^(?:" + CORRECTION_PREFIX + ")?(?:ke|buat|untuk)?\\s*", "");
            context.applyPendingTransferSlot(recipient.trim(), pending.get().amount());
        }
    }

    public void resolveRecentMutationFollowUp(ChatResolutionContext context) {
        if (!context.canAttemptMenuShortcut()) {
            return;
        }
        String normalized = tier0Parser.normalizeTypos(context.getMessage());
        if (normalized.split("\\s+").length > 8) {
            return;
        }
        boolean mentionsPeriod = MUTATION_FOLLOWUP_PERIOD.matcher(normalized).find();
        ParsedMutationCriteria current = tier0Parser.parseMutationCriteria(normalized);
        boolean mentionsCategoryOrKeyword = current.categoryCode() != null
                || current.keywordFilter() != null
                || current.isIncomeQuery();
        boolean hasFollowUpPrefix = MUTATION_FOLLOWUP_PREFIX.matcher(normalized).find();
        if (!mentionsPeriod && !(mentionsCategoryOrKeyword && hasFollowUpPrefix)) {
            return;
        }

        Optional<String> recentMutation = transferFollowUpService.findRecentMutationMessage(
                context.getUserId(), context.getRawRequest().sessionId()
        );
        if (recentMutation.isEmpty()) {
            return;
        }

        ParsedMutationCriteria previous = tier0Parser.parseMutationCriteria(
                tier0Parser.normalizeTypos(recentMutation.get())
        );
        String period = mentionsPeriod ? current.period() : previous.period();
        String periodLabel = mentionsPeriod ? current.periodLabel() : previous.periodLabel();
        var startInclusive = mentionsPeriod ? current.startInclusive() : previous.startInclusive();
        var endExclusive = mentionsPeriod ? current.endExclusive() : previous.endExclusive();

        String categoryCode = mentionsCategoryOrKeyword ? current.categoryCode() : previous.categoryCode();
        String categoryLabel = mentionsCategoryOrKeyword ? current.categoryLabel() : previous.categoryLabel();
        String keywordFilter = mentionsCategoryOrKeyword ? current.keywordFilter() : previous.keywordFilter();
        boolean isIncome = mentionsCategoryOrKeyword ? current.isIncomeQuery() : previous.isIncomeQuery();

        context.applyMutationFollowUp(new ParsedMutationCriteria(
                period, periodLabel, categoryCode, categoryLabel, keywordFilter, isIncome, startInclusive, endExclusive
        ));
    }

    private void applyPendingSuggestionResolution(
            ChatResolutionContext context,
            PendingSuggestion pendingSuggestion
    ) {
        ConfirmationReplyEnum confirmationReply = transferFollowUpParser.classifyReply(context.getMessage());
        Optional<SuggestedRecipient> selectedRecipient =
                findMatchingSuggestedRecipient(context, pendingSuggestion, confirmationReply);

        if (selectedRecipient.isPresent()) {
            applySelectedSuggestedRecipient(context, pendingSuggestion, selectedRecipient.get());
            return;
        }

        switch (confirmationReply) {
            case NO -> context.applyConfirmationClarification(new AssistantChatResponse(
                    null,
                    AssistantIntentTypeEnum.CLARIFICATION.name(),
                    AssistantReplyMessageEnum.SUGGESTION_REJECTED_CLARIFICATION.getTemplate(),
                    null
            ));
            case YES -> context.applyConfirmationDisambiguation(
                    pendingSuggestion.amount(),
                    pendingSuggestion.queryName(),
                    buildSuggestionDisambiguationResponse(context.getUserId(), pendingSuggestion)
            );
            case NONE -> {
                // Keep context unchanged so subsequent follow-up or LLM fallback stages can interpret the message.
            }
        }
    }

    private void applySelectedSuggestedRecipient(
            ChatResolutionContext context,
            PendingSuggestion pendingSuggestion,
            SuggestedRecipient selectedRecipient
    ) {
        String sessionId = context.getRawRequest().sessionId();
        AssistantChatRequest requestWithSelectedRecipient = new AssistantChatRequest(
                sessionId,
                context.getRawRequest().message(),
                context.getRawRequest().preferredSourceAccountId(),
                selectedRecipient.id(),
                context.getRawRequest().intentHint()
        );
        ActiveDraft activeDraft =
                transferFollowUpService.findActiveDraft(context.getUserId(), sessionId).orElse(null);
        context.applySelectedSuggestion(
                requestWithSelectedRecipient,
                pendingSuggestion.amount(),
                selectedRecipient.displayName(),
                activeDraft
        );
    }

    private AssistantChatResponse buildSuggestionDisambiguationResponse(
            String userId,
            PendingSuggestion pendingSuggestion
    ) {
        return new AssistantChatResponse(
                null,
                AssistantIntentTypeEnum.DISAMBIGUATION.name(),
                AssistantReplyMessageEnum.SUGGESTION_MULTIPLE_DISAMBIGUATION.format(pendingSuggestion.queryName()),
                assistantTransferService.buildDisambiguationPayloadForSuggestions(
                        userId,
                        pendingSuggestion.queryName(),
                        pendingSuggestion.amount(),
                        pendingSuggestion.candidates()
                )
        );
    }

    private Optional<SuggestedRecipient> findMatchingSuggestedRecipient(
            ChatResolutionContext context,
            PendingSuggestion pendingSuggestion,
            ConfirmationReplyEnum confirmationReply
    ) {
        return findRecipientBySelectedOption(context, pendingSuggestion)
                .or(() -> findSingleConfirmedRecipient(pendingSuggestion, confirmationReply))
                .or(() -> findRecipientMentionedByName(context, pendingSuggestion, confirmationReply));
    }

    private Optional<SuggestedRecipient> findRecipientBySelectedOption(
            ChatResolutionContext context,
            PendingSuggestion pendingSuggestion
    ) {
        if (!context.hasSelectedOption()) {
            return Optional.empty();
        }
        String selectedOptionId = context.getRawRequest().selectedOptionId().trim();
        return pendingSuggestion.candidates().stream()
                .filter(candidate -> candidate.id().equals(selectedOptionId))
                .findFirst();
    }

    private Optional<SuggestedRecipient> findSingleConfirmedRecipient(
            PendingSuggestion pendingSuggestion,
            ConfirmationReplyEnum confirmationReply
    ) {
        if (confirmationReply != ConfirmationReplyEnum.YES
                || pendingSuggestion.candidates().size() != 1) {
            return Optional.empty();
        }
        return Optional.of(pendingSuggestion.candidates().getFirst());
    }

    private Optional<SuggestedRecipient> findRecipientMentionedByName(
            ChatResolutionContext context,
            PendingSuggestion pendingSuggestion,
            ConfirmationReplyEnum confirmationReply
    ) {
        if (confirmationReply == ConfirmationReplyEnum.NO) {
            return Optional.empty();
        }
        return transferFollowUpParser.pickCandidateByName(context.getMessage(), pendingSuggestion.candidates());
    }

    private void applyActiveDraftFollowUp(
            ChatResolutionContext context,
            ActiveDraft activeDraft,
            Supplier<Optional<ExtractedNluIntent>> llmIntentSupplier
    ) {
        Optional<RelativeAmount> relativeAmountAdjustment =
                transferFollowUpParser.parseRelativeAmount(context.getMessage(), activeDraft.amount());

        Optional<String> invalidAdjustmentNote = relativeAmountAdjustment
                .filter(adjustment -> !adjustment.valid())
                .map(RelativeAmount::note);
        if (invalidAdjustmentNote.isPresent()) {
            context.applyConfirmationClarification(new AssistantChatResponse(
                    null,
                    AssistantIntentTypeEnum.CLARIFICATION.name(),
                    AssistantReplyMessageEnum.INVALID_RELATIVE_AMOUNT_CLARIFICATION.format(invalidAdjustmentNote.get()),
                    null
            ));
            return;
        }

        FollowUpSlots extractedSlots =
                extractAdjustedFollowUpSlots(context, relativeAmountAdjustment);
        if (extractedSlots.isEmpty()
                || shouldDeferToNonTransferIntent(context, relativeAmountAdjustment.isPresent(), llmIntentSupplier)) {
            return;
        }

        context.applyActiveDraftRevision(activeDraft, extractedSlots);
    }

    private FollowUpSlots extractAdjustedFollowUpSlots(
            ChatResolutionContext context,
            Optional<RelativeAmount> relativeAmountAdjustment
    ) {
        FollowUpSlots extractedSlots =
                transferFollowUpService.extractSlots(context.getUserId(), context.getMessage());
        return relativeAmountAdjustment
                .map(extractedSlots::withRelativeAmount)
                .orElse(extractedSlots);
    }

    private boolean shouldDeferToNonTransferIntent(
            ChatResolutionContext context,
            boolean hasRelativeAmountRevision,
            Supplier<Optional<ExtractedNluIntent>> llmIntentSupplier
    ) {
        if (context.getResolvedAction() != ParsedAction.UNKNOWN
                || hasRelativeAmountRevision
                || transferFollowUpParser.isBareAmountRevision(context.getMessage())) {
            return false;
        }
        double minConfidence = AssistantPolicyEnum.LLM_MIN_CONFIDENCE_PERCENT.asPercentRate();
        return llmIntentSupplier.get()
                .filter(extractedIntent -> extractedIntent.confidence() >= minConfidence)
                .map(extractedIntent -> AssistantLlmActionEnum.toParsedAction(extractedIntent.action()))
                .filter(llmAction -> llmAction != ParsedAction.TRANSFER && llmAction != ParsedAction.UNKNOWN)
                .isPresent();
    }
}
