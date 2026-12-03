package id.bni.nara.module.gamification.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuestSyncService {

    private final JdbcTemplate jdbcTemplate;

    public QuestSyncService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Synchronizes Dual-Track Quest progress on successful transactions.
     * Enforces RSK-04: 0 Healthy XP is awarded from raw transaction nominal amount.
     */
    @Transactional
    public void syncQuestProgress(String userId, String categoryCode, long amount) {
        if (amount <= 0) {
            return;
        }
        jdbcTemplate.update(
                """
                UPDATE USER_QUESTS
                SET current_spend = current_spend + ?
                WHERE user_id = ?
                  AND status = 'ACTIVE'
                  AND quest_type = 'SPEND_CAP'
                  AND (category_code = ? OR category_code = 'ALL')
                """,
                amount, userId, categoryCode
        );

        jdbcTemplate.update(
                """
                UPDATE USER_QUESTS
                SET current_count = current_count + 1,
                    status = CASE
                        WHEN target_count IS NOT NULL AND (current_count + 1) >= target_count THEN 'COMPLETED'
                        ELSE status
                    END
                WHERE user_id = ?
                  AND status = 'ACTIVE'
                  AND quest_type = 'ACTION_COUNT'
                  AND (category_code = ? OR category_code = 'ALL')
                """,
                userId, categoryCode
        );
    }
}
