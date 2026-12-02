package id.bni.nara.modules.assistant;

import com.fasterxml.jackson.annotation.JsonInclude;
import id.bni.nara.modules.accounts.AccountsDtos.AccountItemDto;
import id.bni.nara.modules.gamification.GamificationDtos.QuestItemDto;
import id.bni.nara.modules.insights.InsightsDtos.CategoryTransactionItemDto;
import id.bni.nara.modules.transfers.TransfersDtos.TransferInquiryDataDto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.util.List;

public final class AssistantDtos {

    private AssistantDtos() {
    }

    public record AssistantClientIntentHintDto(
            String tier0Action,
            Long extractedAmount,
            String recipientHint,
            String confidence,
            String source
    ) {}

    public record AssistantChatRequest(
            @NotBlank(message = "sessionId wajib diisi.") String sessionId,
            @NotBlank(message = "Pesan tidak boleh kosong.") String message,
            String preferredSourceAccountId,
            String selectedOptionId,
            AssistantClientIntentHintDto intentHint
    ) {}

    public record AssistantChatResponse(
            String intentId,
            String intentType,
            String replyText,
            AssistantPayload payload
    ) {}

    public record AssistantVoiceTranscribeResponse(
            String transcript,
            Integer durationSec
    ) {}

    public record AssistantVoiceResponse(
            String transcript,
            AssistantChatResponse assistant
    ) {}

    public record AssistantTopupBillExecuteRequest(
            @NotBlank(message = "intentId wajib diisi.") String intentId,
            @NotBlank(message = "inquiryToken wajib diisi.") String inquiryToken,
            @NotBlank(message = "optionId wajib diisi.") String optionId,
            @NotBlank(message = "Rekening sumber wajib diisi.") String sourceAccountId,
            @Positive(message = "Nominal top-up harus lebih dari 0.") long amount,
            @NotBlank(message = "PIN wajib diisi.") String pin
    ) {}

    public sealed interface AssistantPayload permits
            AssistantTransferPayload,
            AssistantDisambiguationPayload,
            AssistantNotFoundPayload,
            AssistantInsufficientBalancePayload,
            AssistantTopupBillPayload,
            AssistantTopupBillMultiPayload,
            AssistantMutationQueryPayload,
            AssistantSpendingAnomalyPayload,
            AssistantQuestProgressPayload {
        String kind();
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AssistantTransferPayload(
            String kind,
            TransferInquiryDataDto inquiry,
            AccountItemDto sourceAccount,
            long amount,
            long adminFee,
            boolean isExtremeAmount,
            String extremeWarningText
    ) implements AssistantPayload {}

    public record AssistantRecipientCandidateDto(
            String id,
            String aliasName,
            String accountHolderName,
            String bankCode,
            String bankName,
            String accountNumber,
            String last4Digits,
            String initials
    ) {}

    public record AssistantDisambiguationPayload(
            String kind,
            String queryName,
            Long amount,
            List<AssistantRecipientCandidateDto> candidates
    ) implements AssistantPayload {}

    public record AssistantNotFoundPayload(
            String kind,
            String queryName
    ) implements AssistantPayload {}

    public record PendingTargetDto(
            String type,
            String bankCode,
            String accountNumber,
            long amount
    ) {}

    public record AssistantInsufficientBalancePayload(
            String kind,
            long requiredAmount,
            long availableBalance,
            AccountItemDto currentSource,
            List<AccountItemDto> alternativeSources,
            PendingTargetDto pendingTarget
    ) implements AssistantPayload {}

    public record AssistantTopupBillOptionDto(
            String id,
            String category,
            String providerCode,
            String providerName,
            String customerId,
            String customerLabel,
            Long billAmount,
            long adminFee
    ) {}

    public record AssistantTopupBillPayload(
            String kind,
            AssistantTopupBillOptionDto option,
            long amount,
            AccountItemDto sourceAccount,
            String inquiryToken
    ) implements AssistantPayload {}

    public record AssistantTopupBillMultiPayload(
            String kind,
            String categoryLabel,
            Long requestedAmount,
            List<AssistantTopupBillOptionDto> options
    ) implements AssistantPayload {}

    public record AssistantMutationQueryPayload(
            String kind,
            String period,
            String periodLabel,
            String categoryCode,
            String categoryLabel,
            long totalAmount,
            int transactionCount,
            List<CategoryTransactionItemDto> topTransactions
    ) implements AssistantPayload {}

    public record SpendingAnomalyItemDto(
            String categoryCode,
            String categoryName,
            String iconKey,
            String color,
            long currentAmount,
            long baselineAverage,
            long deltaAmount,
            double increasePercentage,
            String period
    ) {}

    public record AssistantSpendingAnomalyPayload(
            String kind,
            String periodLabel,
            String baselineLabel,
            long totalCurrentExpense,
            long totalBaselineExpense,
            double overallIncreasePct,
            List<SpendingAnomalyItemDto> anomalies,
            List<QuestItemDto> suggestedQuests
    ) implements AssistantPayload {}

    public record AssistantQuestProgressPayload(
            String kind,
            List<QuestItemDto> quests,
            int unlockedBadgeCount,
            int availableVoucherCount
    ) implements AssistantPayload {}
}
