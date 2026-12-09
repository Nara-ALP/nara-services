package id.bni.nara.module.insights.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "RECAP_SETTINGS")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class RecapSetting {

    public static final int DEFAULT_START_DAY = 1;

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "start_day_of_month", nullable = false)
    private Integer startDayOfMonth = DEFAULT_START_DAY;

    @Column(name = "weekly_highlight_notif", nullable = false)
    private Integer weeklyHighlightNotif = 1;

    @Column(name = "monthly_highlight_notif", nullable = false)
    private Integer monthlyHighlightNotif = 1;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public RecapSetting(String userId) {
        this.userId = userId;
    }

    public boolean isWeeklyHighlightEnabled() {
        return weeklyHighlightNotif != null && weeklyHighlightNotif == 1;
    }

    public boolean isMonthlyHighlightEnabled() {
        return monthlyHighlightNotif != null && monthlyHighlightNotif == 1;
    }
}
