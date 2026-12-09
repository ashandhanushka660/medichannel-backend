package com.medichannel.dto.appointment;

import java.time.LocalDate;
import java.util.UUID;

import com.medichannel.enums.ConsultationPeriod;
import com.medichannel.enums.ConsultationType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PreferredSlotBookingRequest(
        @NotNull UUID doctorId,
        @NotNull LocalDate sessionDate,
        @NotNull ConsultationPeriod period,
        @NotNull ConsultationType consultationType,
        @NotBlank @Size(min = 5, max = 500) String reason
) {
}
