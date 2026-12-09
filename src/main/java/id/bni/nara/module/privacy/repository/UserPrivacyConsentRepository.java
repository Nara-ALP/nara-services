package id.bni.nara.module.privacy.repository;

import id.bni.nara.module.privacy.model.entity.UserPrivacyConsent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserPrivacyConsentRepository extends JpaRepository<UserPrivacyConsent, String> {
}
