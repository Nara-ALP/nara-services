package id.bni.nara.module.privacy.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.auth.service.SecurityEventService;
import id.bni.nara.module.privacy.model.dto.request.AssistantPrivacyUpdateRequest;
import id.bni.nara.module.privacy.model.dto.response.AssistantPrivacySettingsDto;
import id.bni.nara.module.privacy.model.dto.response.PrivacyAuditEntryDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.Map;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Service
public class PrivacyService {

    private final JdbcTemplate jdbcTemplate;
    private final SecurityEventService securityEventService;

    public PrivacyService(JdbcTemplate jdbcTemplate, SecurityEventService securityEventService) {
        this.jdbcTemplate = jdbcTemplate;
        this.securityEventService = securityEventService;
    }

    @Transactional(readOnly = true)
    public boolean isAnomalyAllowed(String userId) {
        return isFlagEnabled(userId, "allow_anomaly_analysis");
    }

    @Transactional(readOnly = true)
    public boolean isWrappedAllowed(String userId) {
        return isFlagEnabled(userId, "allow_wrapped_analytics");
    }

    @Transactional(readOnly = true)
    public boolean isQuestAllowed(String userId) {
        return isFlagEnabled(userId, "allow_quest_personalization");
    }

    private boolean isFlagEnabled(String userId, String column) {
        List<Integer> vals = jdbcTemplate.queryForList(
                "SELECT " + column + " FROM USER_PRIVACY_CONSENTS WHERE user_id = ?",
                Integer.class, userId
        );
        return vals.isEmpty() || vals.getFirst() == 1;
    }

    @Transactional(readOnly = true)
    public AssistantPrivacySettingsDto getSettings(String userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT allow_anomaly_analysis, allow_wrapped_analytics, allow_quest_personalization,
                       consent_version, updated_at
                FROM USER_PRIVACY_CONSENTS WHERE user_id = ?
                """,
                userId
        );
        boolean anomaly = true;
        boolean wrapped = true;
        boolean quest = true;
        String version = "UU-PDP-v1.0";
        String updatedAtLabel = WibTimeUtil.formatDateTimeWib(WibTimeUtil.nowWib());
        if (!rows.isEmpty()) {
            Map<String, Object> r = rows.getFirst();
            anomaly = ((Number) r.get("ALLOW_ANOMALY_ANALYSIS")).intValue() == 1;
            wrapped = ((Number) r.get("ALLOW_WRAPPED_ANALYTICS")).intValue() == 1;
            quest = ((Number) r.get("ALLOW_QUEST_PERSONALIZATION")).intValue() == 1;
            version = String.valueOf(r.get("CONSENT_VERSION"));
            Object ts = r.get("UPDATED_AT");
            if (ts instanceof Timestamp t) {
                updatedAtLabel = WibTimeUtil.formatDateTimeWib(WibTimeUtil.toWib(t.toInstant()));
            } else if (ts instanceof OffsetDateTime odt) {
                updatedAtLabel = WibTimeUtil.formatDateTimeWib(odt);
            }
        }

        List<PrivacyAuditEntryDto> auditTrail = jdbcTemplate.query(
                """
                SELECT id, event_type, created_at
                FROM SECURITY_EVENTS
                WHERE user_id = ? AND event_type IN ('PRIVACY_CONSENT_UPDATED', 'AI_MEMORY_CLEARED')
                ORDER BY created_at DESC
                FETCH FIRST 10 ROWS ONLY
                """,
                (rs, rowNum) -> {
                    OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
                    String evt = rs.getString("event_type");
                    String label = "AI_MEMORY_CLEARED".equals(evt)
                            ? "Memori percakapan Sahabat Wondr dibersihkan"
                            : "Preferensi persetujuan data AI (UU-PDP) diperbarui";
                    return new PrivacyAuditEntryDto(
                            "aud_" + rs.getLong("id"),
                            WibTimeUtil.formatDateTimeWib(created),
                            label
                    );
                },
                userId
        );

        if (auditTrail.isEmpty()) {
            auditTrail = List.of(new PrivacyAuditEntryDto(
                    "aud_init", updatedAtLabel, "Persetujuan awal Sahabat Wondr (" + version + ") aktif"
            ));
        }

        return new AssistantPrivacySettingsDto(
                anomaly, wrapped, quest, updatedAtLabel, version, auditTrail
        );
    }

    @Transactional
    public AssistantPrivacySettingsDto updateSettings(String userId, AssistantPrivacyUpdateRequest req) {
        AssistantPrivacySettingsDto current = getSettings(userId);
        boolean anomaly = req.allowAnomalyAnalysis() != null ? req.allowAnomalyAnalysis() : current.allowAnomalyAnalysis();
        boolean wrapped = req.allowWrappedAnalytics() != null ? req.allowWrappedAnalytics() : current.allowWrappedAnalytics();
        boolean quest = req.allowQuestPersonalization() != null ? req.allowQuestPersonalization() : current.allowQuestPersonalization();
        Timestamp now = Timestamp.from(WibTimeUtil.nowWib().toInstant());

        int updated = jdbcTemplate.update(
                """
                UPDATE USER_PRIVACY_CONSENTS
                SET allow_anomaly_analysis = ?, allow_wrapped_analytics = ?, allow_quest_personalization = ?, updated_at = ?
                WHERE user_id = ?
                """,
                anomaly ? 1 : 0, wrapped ? 1 : 0, quest ? 1 : 0, now, userId
        );
        if (updated == 0) {
            jdbcTemplate.update(
                    """
                    INSERT INTO USER_PRIVACY_CONSENTS (user_id, allow_anomaly_analysis, allow_wrapped_analytics, allow_quest_personalization, consent_version, updated_at)
                    VALUES (?, ?, ?, ?, 'UU-PDP-v1.0', ?)
                    """,
                    userId, anomaly ? 1 : 0, wrapped ? 1 : 0, quest ? 1 : 0, now
            );
        }

        securityEventService.recordSecurityEvent(userId, "PRIVACY_CONSENT_UPDATED",
                Map.of("anomaly", anomaly, "wrapped", wrapped, "quest", quest));
        return getSettings(userId);
    }

    @Transactional
    public AssistantPrivacySettingsDto clearMemory(String userId) {
        Timestamp now = Timestamp.from(WibTimeUtil.nowWib().toInstant());
        jdbcTemplate.update(
                "UPDATE USER_PRIVACY_CONSENTS SET memory_cleared_at = ?, updated_at = ? WHERE user_id = ?",
                now, now, userId
        );
        securityEventService.recordSecurityEvent(userId, "AI_MEMORY_CLEARED", Map.of());
        return getSettings(userId);
    }
}
