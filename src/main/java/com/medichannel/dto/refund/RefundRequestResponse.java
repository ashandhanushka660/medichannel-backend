package com.medichannel.dto.refund;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import com.medichannel.enums.RefundRequestStatus;

public record RefundRequestResponse(
        UUID refundId,
        UUID appointmentId,
        UUID bookingReference,
        Integer appointmentNumber,
        String patientName,
        String doctorName,
        LocalDate sessionDate,
        LocalTime sessionStartTime,
        BigDecimal amount,
        RefundRequestStatus status,
        String reason,
        Instant requestedAt,
        Instant processedAt
) {
}
