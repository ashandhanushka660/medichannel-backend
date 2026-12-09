package com.medichannel.dto.availability;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record DoctorAvailabilityBlockRequest(
        @NotNull UUID doctorId,
        @NotNull LocalDateTime startAt,
        @NotNull LocalDateTime endAt
) {
}
