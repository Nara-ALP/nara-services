package id.bni.nara.module.gamification.repository;

import id.bni.nara.module.gamification.model.entity.BadgeDefinition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BadgeDefinitionRepository extends JpaRepository<BadgeDefinition, String> {

    boolean existsByBadgeCodeIgnoreCase(String badgeCode);

    boolean existsByBadgeCodeAndIsActive(String badgeCode, Integer isActive);

    /** {@code tier} null = all tiers; {@code includeInactive} false = only is_active = 1. */
    @Query("""
            SELECT d FROM BadgeDefinition d
            WHERE (:tier IS NULL OR d.tier = :tier)
              AND (:includeInactive = TRUE OR d.isActive = 1)
            ORDER BY d.createdAt ASC, d.badgeCode ASC
            """)
    List<BadgeDefinition> search(@Param("tier") String tier, @Param("includeInactive") boolean includeInactive);

    long countByIsActive(Integer isActive);
}
