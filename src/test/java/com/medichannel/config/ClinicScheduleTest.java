package com.medichannel.config;

import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import com.medichannel.enums.ConsultationPeriod;
import com.medichannel.enums.ConsultationType;

import static org.assertj.core.api.Assertions.assertThat;

class ClinicScheduleTest {

    @Test
    void bookingDeadlinesUseTheTypeSpecificClosingWindows() {
        assertThat(ClinicSchedule.bookingCloseMinutes(
                ConsultationType.PHYSICAL
        )).isEqualTo(60);
        assertThat(ClinicSchedule.bookingCloseMinutes(
                ConsultationType.ONLINE
        )).isEqualTo(30);

        LocalTime now = LocalTime.of(9, 0);
        assertThat(ClinicSchedule.bookingCutoff(
                now,
                ConsultationType.PHYSICAL
        )).isEqualTo(LocalTime.of(10, 0));
        assertThat(ClinicSchedule.bookingCutoff(
                now,
                ConsultationType.ONLINE
        )).isEqualTo(LocalTime.of(9, 30));
    }

    @Test
    void aRolledOverCutoffClosesAllRemainingSessionsForToday() {
        assertThat(ClinicSchedule.bookingCutoff(
                LocalTime.of(23, 30),
                ConsultationType.PHYSICAL
        )).isEqualTo(LocalTime.MAX);
    }

    @Test
    void anyNonEmptyTimeWindowIsAllowed() {
        assertThat(ClinicSchedule.isAllowedWindow(
                LocalTime.of(7, 0),
                LocalTime.of(11, 0)
        )).isTrue();
        assertThat(ClinicSchedule.isAllowedWindow(
                LocalTime.of(13, 0),
                LocalTime.of(15, 0)
        )).isTrue();
        assertThat(ClinicSchedule.isAllowedWindow(
                LocalTime.of(7, 0),
                LocalTime.of(16, 0)
        )).isTrue();
        assertThat(ClinicSchedule.isAllowedWindow(
                LocalTime.of(11, 0),
                LocalTime.of(13, 0)
        )).isTrue();
        assertThat(ClinicSchedule.isAllowedWindow(
                LocalTime.of(11, 0),
                LocalTime.of(11, 0)
        )).isFalse();
    }

    @Test
    void legacyPeriodFiltersEndOneHourAfterTheirStart() {
        assertThat(ClinicSchedule.periodEnd(null))
                .isEqualTo(LocalTime.of(23, 59, 59));
        assertThat(ClinicSchedule.periodEnd(LocalTime.of(7, 0)))
                .isEqualTo(LocalTime.of(8, 0));
        assertThat(ClinicSchedule.periodEnd(LocalTime.of(13, 0)))
                .isEqualTo(LocalTime.of(14, 0));
    }

    @Test
    void noFixedBreakClosesBookingAndLegacyPeriodsMapByNoon() {
        assertThat(ClinicSchedule.isBreak(LocalTime.of(10, 59))).isFalse();
        assertThat(ClinicSchedule.isBreak(LocalTime.of(11, 0))).isFalse();
        assertThat(ClinicSchedule.isBreak(LocalTime.of(12, 59))).isFalse();
        assertThat(ClinicSchedule.isBreak(LocalTime.of(13, 0))).isFalse();

        assertThat(ClinicSchedule.periodFor(LocalTime.of(7, 0)))
                .isEqualTo(ConsultationPeriod.MORNING);
        assertThat(ClinicSchedule.periodFor(LocalTime.of(13, 0)))
                .isEqualTo(ConsultationPeriod.EVENING);
        assertThat(ClinicSchedule.periodFor(LocalTime.of(11, 0)))
                .isEqualTo(ConsultationPeriod.MORNING);
        assertThat(ClinicSchedule.periodFor(LocalTime.NOON))
                .isEqualTo(ConsultationPeriod.EVENING);
    }

    @Test
    void sessionAndDailyCapacityAreSixtyPatients() {
        assertThat(ClinicSchedule.MAX_APPOINTMENTS_PER_SESSION).isEqualTo(60);
        assertThat(ClinicSchedule.MAX_APPOINTMENTS_PER_DAY).isEqualTo(60);
        assertThat(ClinicSchedule.MINUTES_PER_PATIENT).isEqualTo(30);
        assertThat(ClinicSchedule.MAX_SLOT_MINUTES).isEqualTo(30);
    }
}
