package com.medichannel.dto.doctor;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record DoctorFollowUpRequest(
        @NotNull(message = "A follow-up session is required.")
        UUID sessionId
) {
}
