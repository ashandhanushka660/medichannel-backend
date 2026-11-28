package com.medichannel.dto.session;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import com.medichannel.enums.ConsultationType;
import com.medichannel.enums.SessionStatus;

/**
 * Manager-facing session row. Extends the public session shape with live
 * queue counters so the dashboard and session-management table can render
 * "now serving" without per-session queue requests.
 */
public record ManagerSessionResponse(

        UUID sessionId,

        UUID doctorId,
        String doctorName,
        boolean doctorAvailable,
        String specialisation,

        UUID roomId,
        String roomNumber,

        LocalDate sessionDate,
        LocalTime startTime,
        LocalTime endTime,

        ConsultationType consultationType,

        int maxAppointments,
        int remainingAppointments,
        int minutesPerPatient,

        BigDecimal feeLkr,
        int delayMinutes,

        SessionStatus status,

        Integer nowServing,
        Integer nextNumber,

        Instant createdAt,
        Instant updatedAt

) {
}
