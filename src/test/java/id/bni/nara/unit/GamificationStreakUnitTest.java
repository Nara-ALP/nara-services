package id.bni.nara.unit;

import id.bni.nara.module.gamification.service.GamificationService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GamificationStreakUnitTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

    private static int streak(int... daysAgo) {
        return GamificationService.countStreak(
                java.util.Arrays.stream(daysAgo).mapToObj(TODAY::minusDays).toList(), TODAY);
    }

    @Test
    void countsConsecutiveDaysEndingToday() {
        assertThat(streak(0, 1, 2)).isEqualTo(3);
    }

    @Test
    void streakEndingYesterdayIsStillAlive() {
        assertThat(streak(1, 2)).isEqualTo(2);
    }

    @Test
    void gapBreaksTheStreak() {
        assertThat(streak(0, 1, 3, 4)).isEqualTo(2);
    }

    @Test
    void lastActivityTwoDaysAgoMeansNoStreak() {
        assertThat(streak(2, 3)).isZero();
    }

    @Test
    void noActivityMeansNoStreak() {
        assertThat(GamificationService.countStreak(List.of(), TODAY)).isZero();
    }
}
