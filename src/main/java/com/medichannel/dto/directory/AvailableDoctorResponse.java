package com.medichannel.dto.directory;

import java.math.BigDecimal;
import java.util.UUID;

public record AvailableDoctorResponse(
        UUID doctorId,
        String firstName,
        String lastName,
        String specialisation,
        UUID specialisationId,
        BigDecimal consultationFee
) {
}
