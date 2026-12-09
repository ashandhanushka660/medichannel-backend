package com.medichannel.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.medichannel.enums.AppointmentStatus;
import com.medichannel.enums.PaymentMethod;
import com.medichannel.enums.PaymentStatus;

class AppointmentRescheduleUnitTests {

    @Test
    void patientCanCancelPaidBookingForRefundProcessing() {
        DoctorSession session = new DoctorSession();
        Patient patient = new Patient();
        Appointment appointment = new Appointment(session, patient, "protected reason");
        Instant now = Instant.parse("2026-04-04T10:00:00Z");
        appointment.acceptByDoctor(now);
        appointment.markPaid(PaymentMethod.CARD);

        appointment.cancelForPatient(now, "protected cancellation reason");

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals(now, appointment.getCancelledAt());
        assertEquals(PaymentStatus.PAID, appointment.getPaymentStatus());
    }

    @Test
    void reschedulingRecalculatesWhetherTheExistingPaymentCoversTheNewFee() {
        DoctorSession originalSession = new DoctorSession();
        DoctorSession destination = org.mockito.Mockito.mock(DoctorSession.class);
        org.mockito.Mockito.when(destination.getFeeLkr())
                .thenReturn(new BigDecimal("12000.00"));
        Appointment appointment = new Appointment(
                originalSession,
                new Patient(),
                "protected reason"
        );

        appointment.rescheduleTo(destination, new BigDecimal("10000.00"));
        assertEquals(PaymentStatus.PENDING, appointment.getPaymentStatus());
        assertEquals(destination, appointment.getSession());

        appointment.rescheduleTo(destination, new BigDecimal("12000.00"));
        assertEquals(PaymentStatus.PAID, appointment.getPaymentStatus());
    }
}
