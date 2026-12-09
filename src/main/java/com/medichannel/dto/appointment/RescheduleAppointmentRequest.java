package com.medichannel.dto.appointment;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record RescheduleAppointmentRequest(
        @NotNull(message = "A destination session is required.")
        UUID sessionId
) {
}
