package id.bni.nara.module.admin.support;

import id.bni.nara.common.api.Pagination;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.WibTimeUtil;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Small helpers shared by the Web Admin services: entity ↔ DTO conversions, pagination metadata,
 * standard admin errors, and audit-trail detail building.
 */
public final class AdminSupport {

    private AdminSupport() {
    }

    // ---------- conversions ----------

    /** Boolean → Oracle NUMBER(1) flag. */
    public static int flag(boolean value) {
        return value ? 1 : 0;
    }

    /** Oracle NUMBER(1) flag → boolean. */
    public static boolean isOn(Integer flag) {
        return flag != null && flag == 1;
    }

    public static long money(BigDecimal value) {
        return value != null ? value.longValue() : 0L;
    }

    public static Long moneyOrNull(BigDecimal value) {
        return value != null ? value.longValue() : null;
    }

    public static String iso(OffsetDateTime value) {
        return value != null ? WibTimeUtil.toIsoWib(value) : null;
    }

    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static Pagination pagination(int page, int size, long totalElements) {
        int totalPages = size > 0 ? (int) ((totalElements + size - 1) / size) : 0;
        return new Pagination(page, size, totalElements, totalPages, page + 1 < totalPages, page > 0);
    }

    // ---------- standard admin errors ----------

    public static BusinessException notFound(String message) {
        return new BusinessException(HttpStatus.NOT_FOUND, ErrorCodeEnum.RESOURCE_NOT_FOUND, message);
    }

    public static BusinessException duplicate(String field, String value, String message) {
        return new BusinessException(HttpStatus.CONFLICT, ErrorCodeEnum.DUPLICATE_CODE, message,
                Map.of("field", field, "value", value));
    }

    public static BusinessException invalid(String field, String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, ErrorCodeEnum.VALIDATION_ERROR, message,
                Map.of("field", field));
    }

    // ---------- audit trail ----------

    /** Records {field: {from, to}} for every field whose value changed, for the audit trail detail. */
    public static void putChange(Map<String, Object> changes, String field, Object from, Object to) {
        if (!Objects.equals(from, to)) {
            Map<String, Object> diff = new LinkedHashMap<>();
            diff.put("from", from);
            diff.put("to", to);
            changes.put(field, diff);
        }
    }

    public static Map<String, Object> auditDetail(String adminUserId, Map<String, Object> extra) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("adminUserId", adminUserId);
        if (extra != null) {
            detail.putAll(extra);
        }
        return detail;
    }
}
