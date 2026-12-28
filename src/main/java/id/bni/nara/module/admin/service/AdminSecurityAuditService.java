package id.bni.nara.module.admin.service;

import id.bni.nara.common.api.Pagination;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.constants.AdminAuditEventSummaryEnum;
import id.bni.nara.module.admin.model.constants.AdminAuditPolicyEnum;
import id.bni.nara.module.admin.model.dto.response.SecurityEventItemDto;
import id.bni.nara.module.admin.repository.AdminSecurityAuditRepository;
import id.bni.nara.module.admin.support.AdminSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Focused service for querying and formatting append-only security audit trails (extracted from AdminService per SRP).
 */
@Service
@RequiredArgsConstructor
public class AdminSecurityAuditService {

    /** A page of security events; {@code pagination} is null when the caller used the original {@code limit} mode. */
    public record SecurityEventPage(List<SecurityEventItemDto> items, Pagination pagination) {
    }

    private final AdminSecurityAuditRepository adminSecurityAuditRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<SecurityEventItemDto> getSecurityEvents(String eventType, String userId, int limit) {
        return getSecurityEvents(eventType, userId, null, null, null, null, limit).items();
    }

    @Transactional(readOnly = true)
    public SecurityEventPage getSecurityEvents(
            String eventType, String userId, String from, String to, Integer page, Integer size, int limit
    ) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (eventType != null && !eventType.isBlank()) {
            where.append(" AND e.event_type = ? ");
            params.add(eventType.trim().toUpperCase());
        }
        if (userId != null && !userId.isBlank()) {
            where.append(" AND e.user_id = ? ");
            params.add(userId.trim());
        }
        if (from != null && !from.isBlank()) {
            where.append(" AND e.created_at >= ? ");
            params.add(parseLowerBound(from.trim()));
        }
        if (to != null && !to.isBlank()) {
            String trimmed = to.trim();
            if (isDateOnly(trimmed)) {
                where.append(" AND e.created_at < ? ");
                params.add(LocalDate.parse(trimmed).plusDays(1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime());
            } else {
                where.append(" AND e.created_at <= ? ");
                params.add(OffsetDateTime.parse(trimmed));
            }
        }

        Pagination pagination = null;
        boolean paged = page != null;
        long offset = 0L;
        int fetchSize = limit;
        if (paged) {
            int safePage = Math.max(page, 0);
            int safeSize = Math.min(
                    Math.max(size != null ? size : AdminAuditPolicyEnum.DEFAULT_PAGE_SIZE.getValue(), 1),
                    AdminAuditPolicyEnum.MAX_PAGE_SIZE.getValue()
            );
            long total = adminSecurityAuditRepository.countSecurityEvents(where.toString(), params);
            pagination = AdminSupport.pagination(safePage, safeSize, total);
            offset = (long) safePage * safeSize;
            fetchSize = safeSize;
        }

        List<SecurityEventItemDto> items = adminSecurityAuditRepository
                .findSecurityEvents(where.toString(), params, paged, offset, fetchSize)
                .stream()
                .map(row -> new SecurityEventItemDto(
                        row.id(),
                        row.userId(),
                        row.eventType(),
                        row.ipAddress(),
                        row.detailJson(),
                        WibTimeUtil.toIsoWib(row.createdAt()),
                        row.fullName(),
                        AdminAuditEventSummaryEnum.resolveSummary(row.eventType()),
                        parseDetail(row.detailJson())
                ))
                .toList();

        return new SecurityEventPage(items, pagination);
    }

    private static boolean isDateOnly(String value) {
        return value.length() == 10 && value.charAt(4) == '-' && value.charAt(7) == '-';
    }

    private static OffsetDateTime parseLowerBound(String value) {
        return isDateOnly(value)
                ? LocalDate.parse(value).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime()
                : OffsetDateTime.parse(value);
    }

    private JsonNode parseDetail(String detailJson) {
        if (detailJson == null || detailJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(detailJson);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
