package id.bni.nara.module.assistant.service.handler;

import id.bni.nara.module.assistant.model.constants.AssistantIntentTypeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantReplyMessageEnum;
import id.bni.nara.module.assistant.model.dto.internal.IntentDispatchContext;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.support.AssistantFinancialCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@RequiredArgsConstructor
public class SplitBillIntentHandler implements AssistantIntentHandler {

    private final AssistantFinancialCalculator assistantFinancialCalculator;

    @Override
    public Set<ParsedAction> supportedActions() {
        return Set.of(ParsedAction.SPLIT_BILL);
    }

    @Override
    public AssistantChatResponse handle(IntentDispatchContext context) {
        return assistantFinancialCalculator.tryCalculateSplitBill(context.resolved().message())
                .map(reply -> AssistantChatResponse.textOnly(context.intentId(), AssistantIntentTypeEnum.GENERAL_HELP, reply))
                .orElseGet(() -> new AssistantChatResponse(
                        context.intentId(),
                        AssistantIntentTypeEnum.GENERAL_HELP.name(),
                        AssistantReplyMessageEnum.SPLIT_BILL_PROTOTYPE.getTemplate(),
                        null
                ));
    }
}
