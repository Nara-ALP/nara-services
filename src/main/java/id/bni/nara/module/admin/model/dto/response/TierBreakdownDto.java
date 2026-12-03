package id.bni.nara.module.admin.model.dto.response;

public record TierBreakdownDto(String routingTier, int requestCount, double avgLatencyMs, double sharePct) {}
