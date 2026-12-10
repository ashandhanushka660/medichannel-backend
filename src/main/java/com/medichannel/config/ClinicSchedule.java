package com.medichannel.config;

import java.time.LocalTime;

import com.medichannel.entity.DoctorSession;
import com.medichannel.enums.ConsultationPeriod;
import com.medichannel.enums.ConsultationType;

/** Shared clinic periods, doctor duty hours, and appointment limits. */
public final class ClinicSchedule {

    public static final LocalTime MORNING_START = LocalTime.of(7, 0);
    public static final LocalTime MORNING_END = LocalTime.of(12, 30);
    public static final LocalTime EVENING_START = LocalTime.of(13, 30);
    public static final LocalTime EVENING_END = LocalTime.of(15, 0);
    public static final LocalTime DUTY_END = LocalTime.of(16, 0);
    public static final LocalTime SAME_DAY_BOOKING_CUTOFF = EVENING_END;
    public static final int PATIENT_QUEUE_CAPACITY = 30;
    public static final LocalTime START_TIME = MORNING_START;
    public static final LocalTime END_TIME = DUTY_END;
    public static final int HOURS = 9;

    public static final int MIN_SLOT_MINUTES = 5;
    public static final int MAX_SLOT_MINUTES = 30;
    public static final int MINUTES_PER_PATIENT = 10;
    public static final int MAX_APPOINTMENTS_PER_SESSION = 60;
    public static final int MAX_APPOINTMENTS_PER_DAY = 60;

    // BR-06: physical booking closes 60 minutes before the session starts,
    // online booking closes 30 minutes before the session starts.
    public static final int PHYSICAL_BOOKING_CLOSE_MINUTES = 60;
    public static final int ONLINE_BOOKING_CLOSE_MINUTES = 30;

    // BR-07: a patient may cancel an unpaid appointment until three hours
    // before the session starts. Paid appointments are handled by staff.
    public static final int PATIENT_CANCELLATION_CUTOFF_MINUTES = 180;

    private ClinicSchedule() {
    }

    public static int bookingCloseMinutes(ConsultationType consultationType) {
        return consultationType == ConsultationType.PHYSICAL
                ? PHYSICAL_BOOKING_CLOSE_MINUTES
                : ONLINE_BOOKING_CLOSE_MINUTES;
    }

    /**
     * Latest session start that is still bookable at the given wall-clock
     * time. A rolled-over cutoff means no session later today can be booked.
     */
    public static LocalTime bookingCutoff(
            LocalTime now,
            ConsultationType consultationType
    ) {
        LocalTime cutoff = now.plusMinutes(
                bookingCloseMinutes(consultationType)
        );
        return cutoff.isBefore(now) ? LocalTime.MAX : cutoff;
    }

    public static LocalTime periodStartTime(ConsultationPeriod period) {
        if (period == null) {
            throw new IllegalArgumentException("A consultation period is required.");
        }
        return period == ConsultationPeriod.MORNING
                ? MORNING_START
                : EVENING_START;
    }

    public static LocalTime periodEndTime(ConsultationPeriod period) {
        if (period == null) {
            throw new IllegalArgumentException("A consultation period is required.");
        }
        return period == ConsultationPeriod.MORNING
                ? MORNING_END
                : EVENING_END;
    }

    public static boolean isAllowedWindow(LocalTime start, LocalTime end) {
        return start != null
                && end != null
                && end.isAfter(start)
                && ((start.compareTo(MORNING_START) >= 0
                                && end.compareTo(MORNING_END) <= 0)
                        || (start.compareTo(EVENING_START) >= 0
                                && end.compareTo(EVENING_END) <= 0));
    }

    public static String allowedWindowLabel() {
        return "07:00–12:30 or 13:30–15:00";
    }

    /**
     * End of the hourly period filter value sent by older clients.
     */
    public static LocalTime periodEnd(LocalTime period) {
        if (period == null) {
            return LocalTime.of(23, 59, 59);
        }
        return period.plusHours(1);
    }

    public static ConsultationPeriod periodFor(LocalTime start) {
        if (start == null) return null;
        if (start.compareTo(MORNING_START) >= 0
                && start.compareTo(MORNING_END) < 0) {
            return ConsultationPeriod.MORNING;
        }
        if (start.compareTo(EVENING_START) >= 0
                && start.compareTo(EVENING_END) < 0) {
            return ConsultationPeriod.EVENING;
        }
        return null;
    }

    public static boolean isBreak(LocalTime now) {
        return now != null
                && !now.isBefore(MORNING_END)
                && now.isBefore(EVENING_START);
    }

    /**
     * A patient-bookable session stays entirely inside one number-issuing
     * period, supports the configured duration, and has a valid capacity.
     */
    public static boolean isBookableSession(DoctorSession session) {
        return session != null
                && isAllowedWindow(session.getStartTime(), session.getEndTime())
                && session.getMinutesPerPatient() >= MIN_SLOT_MINUTES
                && session.getMinutesPerPatient() <= MAX_SLOT_MINUTES
                && session.getMaxAppointments() >= 1
                && session.getMaxAppointments() <= MAX_APPOINTMENTS_PER_SESSION;
    }

}
