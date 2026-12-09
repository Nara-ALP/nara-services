package id.bni.nara.module.insights.repository;

import id.bni.nara.module.insights.model.entity.RecapSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecapSettingRepository extends JpaRepository<RecapSetting, String> {
}
