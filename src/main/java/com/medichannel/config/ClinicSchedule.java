package com.medichannel.config;

import java.time.LocalTime;

import com.medichannel.entity.DoctorSession;
import com.medichannel.enums.ConsultationType;
import com.medichannel.enums.ConsultationPeriod;

/**
 * Shared session limits and booking cutoffs. Sessions may be scheduled at any
 * time; managers control doctor availability with date/time blocks.
 */
public final class ClinicSchedule {

    // Legacy values retained for demo roster data; they are not booking limits.
    public static final LocalTime MORNING_START = LocalTime.of(7, 0);
    public static final LocalTime MORNING_END = LocalTime.of(11, 0);
    public static final LocalTime EVENING_START = LocalTime.of(13, 0);
    public static final LocalTime EVENING_END = LocalTime.of(15, 0);

    public static final int MIN_SLOT_MINUTES = 5;
    public static final int MAX_SLOT_MINUTES = 30;
    public static final int MINUTES_PER_PATIENT = 30;
    public static final int MAX_APPOINTMENTS_PER_SESSION = 60;
    public static final int MAX_APPOINTMENTS_PER_DAY = 60;
    public static final int PATIENT_SELECTED_SLOT_MINUTES = 30;
    public static final LocalTime START_TIME = LocalTime.MIDNIGHT;
    public static final LocalTime END_TIME = LocalTime.MAX;
    public static final int HOURS = 24;

    // BR-06: physical booking closes 60 minutes before the session starts,
    // online booking closes 30 minutes before the session starts.
    public static final int PHYSICAL_BOOKING_CLOSE_MINUTES = 60;
    public static final int ONLINE_BOOKING_CLOSE_MINUTES = 30;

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

    public static boolean isAllowedWindow(LocalTime start, LocalTime end) {
        return start != null && end != null && !start.equals(end);
    }

    public static String allowedWindowLabel() {
        return "any time of day";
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

    /**
     * Legacy clinic-period helper retained for old appointment clients.
     */
    public static ConsultationPeriod periodFor(LocalTime start) {
        if (start == null) return null;
        return start.isBefore(LocalTime.NOON)
                ? ConsultationPeriod.MORNING
                : ConsultationPeriod.EVENING;
    }

    /**
     * Legacy break helper; the 24/7 schedule has no fixed clinic break.
     */
    public static boolean isBreak(LocalTime now) {
        return false;
    }

    /**
     * A valid bookable session has a real same-day or overnight interval,
     * a supported appointment duration, and no more than 60 places.
     */
    public static boolean isBookableSession(DoctorSession session) {
        return session != null
                && isAllowedWindow(session.getStartTime(), session.getEndTime())
                && session.getMinutesPerPatient() >= MIN_SLOT_MINUTES
                && session.getMinutesPerPatient() <= MAX_SLOT_MINUTES
                && session.getMaxAppointments() >= 1
                && session.getMaxAppointments() <= MAX_APPOINTMENTS_PER_SESSION;
    }

    public static LocalTime sessionEndTime(
            LocalTime start,
            int durationMinutes
    ) {
        return start.plusMinutes(durationMinutes);
    }
}
