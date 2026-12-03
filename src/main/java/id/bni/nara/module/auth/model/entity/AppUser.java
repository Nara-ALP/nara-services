package id.bni.nara.module.auth.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "USERS")
public class AppUser {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "cif_number", length = 20, nullable = false)
    private String cifNumber;

    @Column(name = "email_or_identifier", length = 120, nullable = false)
    private String emailOrIdentifier;

    @Column(name = "full_name", length = 120, nullable = false)
    private String fullName;

    @Column(name = "display_name", length = 60)
    private String displayName;

    @Column(name = "poin_wondr", nullable = false)
    private Integer poinWondr = 0;

    @Column(name = "role", length = 20, nullable = false)
    private String role = "CUSTOMER";

    @Column(name = "status", length = 16, nullable = false)
    private String status = "ACTIVE";

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public String getId() { return id; }
    public String getCifNumber() { return cifNumber; }
    public String getEmailOrIdentifier() { return emailOrIdentifier; }
    public String getFullName() { return fullName; }
    public String getDisplayName() { return displayName; }
    public Integer getPoinWondr() { return poinWondr; }
    public String getRole() { return role; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
