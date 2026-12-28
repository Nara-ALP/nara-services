package id.bni.nara.module.admin.service;

import id.bni.nara.common.api.Pagination;
import id.bni.nara.module.admin.model.dto.response.AdminUserItemDto;
import id.bni.nara.module.admin.repository.AdminUserQueryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static id.bni.nara.module.admin.support.AdminSupport.invalid;
import static id.bni.nara.module.admin.support.AdminSupport.pagination;

/**
 * Read-only customer directory for the Nasabah page. Delegates SQL execution to {@link AdminUserQueryRepository} (SRP).
 */
@Service
@RequiredArgsConstructor
public class AdminUserQueryService {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private final AdminUserQueryRepository adminUserQueryRepository;

    public record UserPage(List<AdminUserItemDto> items, Pagination pagination) {
    }

    @Transactional(readOnly = true)
    public UserPage listUsers(String q, String status, String role, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().toUpperCase(Locale.ROOT) + "%";
            where.append(" AND (UPPER(u.full_name) LIKE ? OR UPPER(u.email) LIKE ? OR UPPER(u.id) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (status != null && !status.isBlank()) {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            switch (normalized) {
                case "PIN_LOCKED" -> where.append(" AND ").append(AdminUserQueryRepository.PIN_LOCKED_PREDICATE);
                case "ACTIVE", "LOCKED", "CLOSED" -> {
                    where.append(" AND u.status = ?");
                    params.add(normalized);
                }
                default -> throw invalid("status", "Filter status hanya ACTIVE, LOCKED, CLOSED, atau PIN_LOCKED.");
            }
        }
        if (role != null && !role.isBlank()) {
            String normalized = role.trim().toUpperCase(Locale.ROOT);
            if (!"ADMIN".equals(normalized) && !"CUSTOMER".equals(normalized)) {
                throw invalid("role", "Filter role hanya ADMIN atau CUSTOMER.");
            }
            where.append(" AND u.role = ?");
            params.add(normalized);
        }

        long total = adminUserQueryRepository.countUsers(where.toString(), params);
        List<AdminUserItemDto> items = adminUserQueryRepository.findUsersPage(
                where.toString(), params, (long) safePage * safeSize, safeSize
        );
        return new UserPage(items, pagination(safePage, safeSize, total));
    }

    @Transactional(readOnly = true)
    public Map<String, Integer> statusCounts() {
        return adminUserQueryRepository.findStatusCounts();
    }
}
