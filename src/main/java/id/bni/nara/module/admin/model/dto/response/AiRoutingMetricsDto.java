package id.bni.nara.module.admin.model.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** {@code period} is only present when the optional {@code ?period=} filter is used. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AiRoutingMetricsDto(int totalAiRequests, double tier0SavingsPct, List<TierBreakdownDto> tiers, String period) {}
