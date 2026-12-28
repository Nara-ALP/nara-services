package id.bni.nara.module.assistant.repository;

import id.bni.nara.module.assistant.parser.RecipientSlotResolver.RecipientCandidate;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Read-only query repository for active recipient candidates used by {@code RecipientSlotResolver}.
 * Keeps raw SQL / {@link JdbcTemplate} strictly inside the repository layer rather than {@code parser/} (SRP).
 */
@Repository
@RequiredArgsConstructor
public class RecipientCandidateRepository {

    private final JdbcTemplate jdbcTemplate;

    public List<RecipientCandidate> findActiveCandidatesByUserId(String userId) {
        return jdbcTemplate.query(
                """
                SELECT alias_name, account_holder_name
                FROM RECIPIENTS
                WHERE user_id = ? AND deleted_at IS NULL
                ORDER BY is_saved DESC, last_transferred_at DESC NULLS LAST
                """,
                (rs, rowNum) -> new RecipientCandidate(rs.getString("alias_name"), rs.getString("account_holder_name")),
                userId
        );
    }
}
