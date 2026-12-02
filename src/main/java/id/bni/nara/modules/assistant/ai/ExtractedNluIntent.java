package id.bni.nara.modules.assistant.ai;

public record ExtractedNluIntent(
        String action,
        String recipientAlias,
        Long amount,
        String ewalletProvider,
        String ewalletHint,
        String categoryCode,
        String period,
        String keywordFilter,
        double confidence
) {
}
