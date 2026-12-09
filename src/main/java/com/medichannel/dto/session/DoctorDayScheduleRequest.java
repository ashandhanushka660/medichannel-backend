package com.medichannel.dto.session;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.medichannel.enums.ConsultationType;
import com.medichannel.enums.SessionCoverage;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record DoctorDayScheduleRequest(

        @NotNull
        UUID doctorId,

        UUID roomId,

        @NotNull
        @FutureOrPresent
        LocalDate sessionDate,

        @NotNull
        ConsultationType consultationType,

        @NotNull
        SessionCoverage coverage,

        @Min(1)
        @Max(30)
        int maxAppointments,

        @Min(5)
        @Max(5)
        int minutesPerPatient,

        @NotNull
        @DecimalMin("0.00")
        @Digits(integer = 8, fraction = 2)
        BigDecimal feeLkr

) {
}
