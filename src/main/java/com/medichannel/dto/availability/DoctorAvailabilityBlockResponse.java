package com.medichannel.dto.availability;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

public record DoctorAvailabilityBlockResponse(
        UUID blockId,
        UUID doctorId,
        String doctorName,
        String specialisation,
        LocalDateTime startAt,
        LocalDateTime endAt,
        boolean active,
        Instant createdAt
) {
}
