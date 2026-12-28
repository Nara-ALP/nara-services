package id.bni.nara.module.assistant.service.resolver;

import id.bni.nara.module.assistant.model.constants.AssistantIntentTypeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantMenuShortcutEnum;
import id.bni.nara.module.assistant.model.constants.AssistantReplyMessageEnum;
import id.bni.nara.module.assistant.model.dto.internal.ChatResolutionContext;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.model.dto.response.AssistantNavigationPayload;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser;
import id.bni.nara.module.assistant.service.AssistantEwalletTopupDraftService;
import id.bni.nara.module.assistant.service.AssistantTransferService;
import id.bni.nara.module.assistant.service.WondrFaqService;
import id.bni.nara.module.assistant.support.AssistantFinancialCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Focused resolver for zero-LLM deterministic self-service replies: fee/limit service info,
 * savings simulation calculator, BNI/wondr FAQ retrieval, and app navigation menu shortcuts
 * (extracted from AssistantIntentResolver per SRP).
 */
@Component
@RequiredArgsConstructor
public class AssistantSelfServiceResolver {

    private static final Pattern FEE_OR_LIMIT = Pattern.compile(
            "\\b(?:biaya(?:nya)?|admin(?:nya)?|tarif(?:nya)?|ongkos|fee|minimal(?:nya)?|minimum|maksimal(?:nya)?|maksimum|limit(?:nya)?)\\b");
    private static final Pattern ASKS = Pattern.compile("\\b(?:berapa\\w*|kena|gratis|ada|apa|apakah|bayar)\\b|\\?");
    private static final Pattern HOW_TO = Pattern.compile("\\bcara(?:nya)?\\b");
    private static final Pattern TRANSFER_TOPIC = Pattern.compile(
            "\\b(?:transfer\\w*|kirim\\w*|tf|trf|bi\\s?-?\\s?fast|antar\\s?bank|(?:bank|beda)\\s+(?:lain|bank)|sesama\\s+bni)\\b");
    private static final Pattern TOPUP_TOPIC = Pattern.compile(
            "\\b(?:top\\s?-?up|isi(?:\\s+ulang|\\s+saldo)?|e-?wallet|go\\s?pay|ovo|link\\s?aja)\\b");
    private static final Pattern NOT_SERVICE_INFO = Pattern.compile(
            "\\b(?:bulan|minggu|tahun|kemarin|total|(?:ke|ter)potong|voucher|quest|misi|ubah|ganti|naik\\w*|tapcash|terminal"
                    + "|bandara|qris|taplus|tabungan|kartu|deposito|game|pulsa)\\b");

    private final Tier0IndonesianParser tier0Parser;
    private final AssistantTransferService assistantTransferService;
    private final AssistantEwalletTopupDraftService assistantEwalletTopupDraftService;
    private final WondrFaqService wondrFaqService;
    private final AssistantFinancialCalculator financialCalculator;

    /**
     * Questions about the service itself ("biaya transfer ke bank lain berapa", "minimal isi gopay berapa",
     * "cara transfer gimana") answered directly without opening a transfer/top-up draft.
     */
    public void resolveServiceInfo(ChatResolutionContext context) {
        String normalized = tier0Parser.normalizeTypos(context.getMessage());
        if (context.hasSelectedOption() || normalized == null || tier0Parser.parseIndonesianAmount(normalized) != null
                || NOT_SERVICE_INFO.matcher(normalized).find()) {
            return;
        }
        boolean aboutTopup = TOPUP_TOPIC.matcher(normalized).find();
        if (!aboutTopup && !TRANSFER_TOPIC.matcher(normalized).find()) {
            return;
        }
        if (FEE_OR_LIMIT.matcher(normalized).find() && ASKS.matcher(normalized).find()) {
            (aboutTopup ? assistantEwalletTopupDraftService.describeLimits(normalized) : assistantTransferService.describeFees())
                    .ifPresent(context::applyMenuShortcut);
        } else if (HOW_TO.matcher(normalized).find()) {
            wondrFaqService.findAnswerResponse(normalized).ifPresent(context::applyMenuShortcut);
        }
    }

    public void resolveDeterministicCalculator(ChatResolutionContext context) {
        if (!context.canAttemptMenuShortcut()) {
            return;
        }
        financialCalculator.tryCalculateSavingsSimulation(context.getMessage())
                .ifPresent(reply -> context.applyMenuShortcut(
                        AssistantChatResponse.textOnly(null, AssistantIntentTypeEnum.GENERAL_HELP, reply)
                ));
    }

    public void resolveEducationalFaqBeforeMenu(ChatResolutionContext context) {
        if (!context.canAttemptMenuShortcut() || !wondrFaqService.isEducationalQuestion(context.getMessage())) {
            return;
        }
        wondrFaqService.findAnswerResponse(context.getMessage())
                .ifPresent(context::applyMenuShortcut);
    }

    public void resolveMenuShortcut(ChatResolutionContext context) {
        if (!context.canAttemptMenuShortcut()) {
            return;
        }
        List<AssistantMenuShortcutEnum> matches = AssistantMenuShortcutEnum.match(context.getMessage());
        if (matches.isEmpty()) {
            return;
        }
        List<AssistantNavigationPayload.Shortcut> buttons = matches.stream()
                .filter(AssistantMenuShortcutEnum::isAvailable)
                .limit(3)
                .map(menu -> new AssistantNavigationPayload.Shortcut(menu.name(), menu.getLabel()))
                .toList();
        List<String> unavailable = matches.stream()
                .filter(menu -> !menu.isAvailable())
                .map(AssistantMenuShortcutEnum::getLabel)
                .toList();

        StringBuilder reply = new StringBuilder();
        if (!buttons.isEmpty()) {
            reply.append(AssistantReplyMessageEnum.MENU_SHORTCUT_FOUND.getTemplate());
        }
        if (!unavailable.isEmpty()) {
            if (!reply.isEmpty()) {
                reply.append(' ');
            }
            reply.append(AssistantReplyMessageEnum.MENU_SHORTCUT_UNAVAILABLE.format(String.join(", ", unavailable)));
            if (buttons.isEmpty()) {
                reply.append(' ').append(AssistantReplyMessageEnum.MENU_SHORTCUT_UNAVAILABLE_HINT.getTemplate());
            }
        }
        AssistantNavigationPayload payload = buttons.isEmpty()
                ? null
                : new AssistantNavigationPayload(AssistantIntentTypeEnum.NAVIGATION.name(), buttons);
        context.applyMenuShortcut(AssistantChatResponse.of(
                null, AssistantIntentTypeEnum.NAVIGATION, reply.toString(), payload));
    }

    public void resolveFallbackFaq(ChatResolutionContext context) {
        if (!context.canAttemptMenuShortcut()) {
            return;
        }
        wondrFaqService.findAnswerResponse(context.getMessage())
                .ifPresent(context::applyMenuShortcut);
    }
}
