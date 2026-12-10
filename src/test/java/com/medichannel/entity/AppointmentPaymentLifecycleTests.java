package com.medichannel.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.medichannel.enums.AppointmentStatus;
import com.medichannel.enums.PaymentMethod;
import com.medichannel.enums.PaymentStatus;

class AppointmentPaymentLifecycleTests {

    @Test
    void paymentCanBeRecordedBeforeDoctorAcceptance() {
        Appointment appointment = newAppointment();

        appointment.markPaid(PaymentMethod.CARD);

        assertEquals(PaymentStatus.PAID, appointment.getPaymentStatus());
        appointment.acceptByDoctor(Instant.now());
        assertEquals("ACCEPTED", appointment.getAcceptanceStatus());
    }

    @Test
    void paidPendingAppointmentCanBeDeclinedForManualRefund() {
        Appointment appointment = newAppointment();
        appointment.markPaid(PaymentMethod.CARD);

        appointment.declineByDoctor(Instant.now(), "encrypted reason");

        assertEquals("DECLINED", appointment.getAcceptanceStatus());
        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals(PaymentStatus.PAID, appointment.getPaymentStatus());
    }

    @Test
    void declinedAppointmentCannotBePaid() {
        Appointment appointment = newAppointment();
        appointment.declineByDoctor(Instant.now(), "encrypted reason");

        assertThrows(
                IllegalStateException.class,
                () -> appointment.markPaid(PaymentMethod.CARD)
        );
    }

    private static Appointment newAppointment() {
        return new Appointment(
                org.mockito.Mockito.mock(DoctorSession.class),
                org.mockito.Mockito.mock(Patient.class),
                "encrypted reason"
        );
    }
}
