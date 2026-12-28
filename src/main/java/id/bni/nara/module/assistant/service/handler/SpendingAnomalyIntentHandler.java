package id.bni.nara.module.assistant.service.handler;

import id.bni.nara.module.assistant.model.dto.internal.IntentDispatchContext;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.service.AssistantAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@RequiredArgsConstructor
public class SpendingAnomalyIntentHandler implements AssistantIntentHandler {

    private final AssistantAnalyticsService assistantAnalyticsService;

    @Override
    public Set<ParsedAction> supportedActions() {
        return Set.of(ParsedAction.SPENDING_ANOMALY);
    }

    @Override
    public AssistantChatResponse handle(IntentDispatchContext context) {
        return assistantAnalyticsService.handleSpendingAnomaly(
                context.resolved().userId(),
                context.intentId()
        );
    }
}
