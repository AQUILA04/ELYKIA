package com.optimize.elykia.customer.application;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TontineContributionReminderJobTest {

    @Test
    void cumulatedReminderCoversTheDaysSinceThePreviousOne() {
        assertThat(TontineContributionReminderJob.daysSincePreviousReminder(
                Set.of(DayOfWeek.MONDAY), DayOfWeek.MONDAY)).isEqualTo(7);
        assertThat(TontineContributionReminderJob.daysSincePreviousReminder(
                Set.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), DayOfWeek.THURSDAY)).isEqualTo(3);
    }
}
