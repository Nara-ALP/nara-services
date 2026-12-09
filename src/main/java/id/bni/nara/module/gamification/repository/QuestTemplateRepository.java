package id.bni.nara.module.gamification.repository;

import id.bni.nara.module.gamification.model.entity.QuestTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuestTemplateRepository extends JpaRepository<QuestTemplate, String> {

    boolean existsByCode(String code);

    List<QuestTemplate> findAllByOrderByCreatedAtDescCodeAsc();

    long countByIsActive(Integer isActive);
}
