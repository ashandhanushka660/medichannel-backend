package com.medichannel.dto.doctor;

import com.medichannel.dto.appointment.AppointmentResponse;
import com.medichannel.dto.queue.SessionQueueResponse;

public record DoctorFollowUpResponse(
        DoctorAppointmentResponse completed,
        AppointmentResponse followUp,
        DoctorAppointmentResponse next,
        boolean paymentRequired,
        SessionQueueResponse queue
) {
}
