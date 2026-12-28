package id.bni.nara.module.assistant.service.handler;

import id.bni.nara.module.assistant.model.dto.internal.IntentDispatchContext;
import id.bni.nara.module.assistant.model.dto.internal.ResolvedChatIntent;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.service.AssistantAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@RequiredArgsConstructor
public class MutationQueryIntentHandler implements AssistantIntentHandler {

    private final AssistantAnalyticsService assistantAnalyticsService;

    @Override
    public Set<ParsedAction> supportedActions() {
        return Set.of(ParsedAction.MUTATION_QUERY);
    }

    @Override
    public AssistantChatResponse handle(IntentDispatchContext context) {
        ResolvedChatIntent resolved = context.resolved();
        return AssistantAnalyticsService.needsExtraMutationInsight(resolved.message())
                ? assistantAnalyticsService.handleMutationQuery(
                        resolved.userId(), context.intentId(), resolved.mutationCriteria(), resolved.message())
                : assistantAnalyticsService.handleMutationQuery(
                        resolved.userId(), context.intentId(), resolved.mutationCriteria());
    }
}
