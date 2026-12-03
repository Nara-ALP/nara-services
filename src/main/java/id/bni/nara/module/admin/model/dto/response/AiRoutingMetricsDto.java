package id.bni.nara.module.admin.model.dto.response;

import java.util.List;

public record AiRoutingMetricsDto(int totalAiRequests, double tier0SavingsPct, List<TierBreakdownDto> tiers) {}
