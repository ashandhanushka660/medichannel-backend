package com.medichannel.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.medichannel.dto.queue.SessionQueueSummary;
import com.medichannel.entity.Appointment;
import com.medichannel.entity.Doctor;
import com.medichannel.entity.DoctorSession;
import com.medichannel.entity.Patient;
import com.medichannel.entity.Role;
import com.medichannel.entity.Specialisation;
import com.medichannel.entity.User;
import com.medichannel.enums.AppointmentStatus;
import com.medichannel.enums.ConsultationType;
import com.medichannel.enums.PaymentStatus;
import com.medichannel.exception.ConflictException;
import com.medichannel.repository.AppointmentRepository;
import com.medichannel.repository.DoctorSessionRepository;
import com.medichannel.repository.NotificationRepository;
import com.medichannel.repository.PatientRepository;
import com.medichannel.repository.RoleRepository;
import com.medichannel.repository.UserRepository;
import com.medichannel.security.PatientDataProtectionService;

/** BR-07: unpaid patient cancellations close three hours before the session. */
class PatientCancellationRuleUnitTests {

    // 04:30 UTC == 10:00 Asia/Colombo, exactly three hours before a 13:00
    // session.
    private static final Instant DEADLINE_INSTANT =
            Instant.parse("2026-11-27T04:30:00Z");
    private static final LocalDate SESSION_DATE =
            LocalDate.of(2026, 11, 27);
    private static final LocalTime SESSION_START = LocalTime.of(13, 0);
    private static final String REASON = "No longer needed";
    private static final String ENCRYPTED_REASON = "v1:encrypted-reason";

    private AppointmentRepository appointmentRepository;
    private PatientRepository patientRepository;
    private UserRepository userRepository;
    private NotificationRepository notificationRepository;
    private PatientDataProtectionService dataProtectionService;
    private RoleRepository roleRepository;
    private NotificationService notificationService;
    private AppointmentAccessPolicy accessPolicy;
    private SessionQueueService sessionQueueService;
    private AuditLogService auditLogService;

    private AppointmentService appointmentService;
    private UUID userId;

    @BeforeEach
    void setUp() {
        appointmentRepository = mock(AppointmentRepository.class);
        patientRepository = mock(PatientRepository.class);
        userRepository = mock(UserRepository.class);
        notificationRepository = mock(NotificationRepository.class);
        dataProtectionService = mock(PatientDataProtectionService.class);
        roleRepository = mock(RoleRepository.class);
        notificationService = mock(NotificationService.class);
        accessPolicy = mock(AppointmentAccessPolicy.class);
        sessionQueueService = mock(SessionQueueService.class);
        auditLogService = mock(AuditLogService.class);

        appointmentService = serviceAt(DEADLINE_INSTANT);
        userId = UUID.randomUUID();
        stubEligiblePatient();
        when(dataProtectionService.encrypt(REASON)).thenReturn(ENCRYPTED_REASON);
    }

    private AppointmentService serviceAt(Instant now) {
        return new AppointmentService(
                appointmentRepository,
                mock(DoctorSessionRepository.class),
                patientRepository,
                userRepository,
                notificationRepository,
                dataProtectionService,
                roleRepository,
                mock(org.springframework.security.crypto.password.PasswordEncoder.class),
                notificationService,
                accessPolicy,
                sessionQueueService,
                mock(DoctorSessionService.class),
                auditLogService,
                Clock.fixed(now, ZoneOffset.UTC)
        );
    }

    private void stubEligiblePatient() {
        Role role = mock(Role.class);
        when(role.getName()).thenReturn("CUSTOMER");

        User user = mock(User.class);
        when(user.getRole()).thenReturn(role);
        when(user.getAccountStatus()).thenReturn("ACTIVE");
        when(user.isEmailVerified()).thenReturn(true);
        when(userRepository.findByIdWithRole(userId)).thenReturn(Optional.of(user));

        Patient patient = mock(Patient.class);
        when(patient.getUser()).thenReturn(user);
        when(patientRepository.findByUserId(userId)).thenReturn(Optional.of(patient));
    }

    private Appointment bookedPendingAppointment(
            AppointmentStatus status,
            PaymentStatus paymentStatus
    ) {
        UUID appointmentId = UUID.randomUUID();

        Specialisation spec = mock(Specialisation.class);
        when(spec.getName()).thenReturn("Cardiology");

        User doctorUser = mock(User.class);
        when(doctorUser.getId()).thenReturn(UUID.randomUUID());

        Doctor doctor = mock(Doctor.class);
        when(doctor.getId()).thenReturn(UUID.randomUUID());
        when(doctor.getFirstName()).thenReturn("Nimal");
        when(doctor.getLastName()).thenReturn("Perera");
        when(doctor.getSpecialisation()).thenReturn(spec);
        when(doctor.getUser()).thenReturn(doctorUser);

        DoctorSession session = mock(DoctorSession.class);
        when(session.getId()).thenReturn(UUID.randomUUID());
        when(session.getSessionDate()).thenReturn(SESSION_DATE);
        when(session.getStartTime()).thenReturn(SESSION_START);
        when(session.getMinutesPerPatient()).thenReturn(15);
        when(session.getFeeLkr()).thenReturn(new BigDecimal("2500.00"));
        when(session.getDoctor()).thenReturn(doctor);
        when(session.getConsultationType()).thenReturn(ConsultationType.PHYSICAL);
        when(session.getRoom()).thenReturn(null);

        SessionQueueSummary summary = mock(SessionQueueSummary.class);
        when(summary.nowServing()).thenReturn(null);
        when(sessionQueueService.buildSummary(session)).thenReturn(summary);

        User patientUser = mock(User.class);
        when(patientUser.getId()).thenReturn(userId);
        Patient appointmentPatient = mock(Patient.class);
        when(appointmentPatient.getUser()).thenReturn(patientUser);

        Appointment appointment = mock(Appointment.class);
        when(appointment.getId()).thenReturn(appointmentId);
        when(appointment.getBookingReference()).thenReturn(UUID.randomUUID());
        when(appointment.getSession()).thenReturn(session);
        when(appointment.getPatient()).thenReturn(appointmentPatient);
        when(appointment.getAppointmentNumber()).thenReturn(3);
        when(appointment.getStatus()).thenReturn(status);
        when(appointment.getPaymentStatus()).thenReturn(paymentStatus);
        when(appointment.getCreatedAt()).thenReturn(Instant.parse("2026-11-01T08:00:00Z"));
        when(appointment.getAcceptanceStatus()).thenReturn("ACCEPTED");

        when(appointmentRepository.findByIdAndPatient_User_Id(appointmentId, userId))
                .thenReturn(Optional.of(appointment));
        when(appointmentRepository.saveAndFlush(appointment)).thenReturn(appointment);
        return appointment;
    }

    @Test
    void unpaidBookingCanBeCancelledExactlyThreeHoursBeforeTheSession() {
        Appointment appointment = bookedPendingAppointment(
                AppointmentStatus.BOOKED, PaymentStatus.PENDING);

        assertThatCode(() -> appointmentService.cancelMyAppointment(
                userId, appointment.getId(), REASON))
                .doesNotThrowAnyException();

        verify(appointment).cancelForPatient(any(Instant.class), eq(ENCRYPTED_REASON));
        verify(appointmentRepository).saveAndFlush(appointment);
        verify(appointmentRepository, never()).delete(any(Appointment.class));
        verify(appointmentRepository, never()).deleteById(any(UUID.class));
    }

    @Test
    void unpaidBookingCanBeCancelledBeforeTheThreeHourDeadline() {
        Appointment appointment = bookedPendingAppointment(
                AppointmentStatus.BOOKED, PaymentStatus.PENDING);
        AppointmentService earlier = serviceAt(Instant.parse("2026-11-27T03:00:00Z"));

        assertThatCode(() -> earlier.cancelMyAppointment(
                userId, appointment.getId(), REASON))
                .doesNotThrowAnyException();

        verify(appointment).cancelForPatient(any(Instant.class), eq(ENCRYPTED_REASON));
        verify(appointmentRepository).saveAndFlush(appointment);
    }

    @Test
    void cancellationAfterTheThreeHourDeadlineIsRejected() {
        Appointment appointment = bookedPendingAppointment(
                AppointmentStatus.BOOKED, PaymentStatus.PENDING);
        AppointmentService later = serviceAt(Instant.parse("2026-11-27T04:30:01Z"));

        assertThatThrownBy(() -> later.cancelMyAppointment(
                userId, appointment.getId(), REASON))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("at least 3 hours before");

        verify(appointment, never()).cancelForPatient(any(), any());
        verify(appointmentRepository, never()).saveAndFlush(any(Appointment.class));
    }

    @Test
    void paidBookingCannotBeCancelledByThePatient() {
        Appointment appointment = bookedPendingAppointment(
                AppointmentStatus.BOOKED, PaymentStatus.PAID);

        assertThatThrownBy(() -> appointmentService.cancelMyAppointment(
                userId, appointment.getId(), REASON))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Paid appointments cannot be cancelled");

        verify(appointment, never()).cancelForPatient(any(), any());
        verify(appointmentRepository, never()).saveAndFlush(any(Appointment.class));
    }

    @Test
    void paidQueueAppointmentCannotBeCancelledByThePatient() {
        Appointment appointment = bookedPendingAppointment(
                AppointmentStatus.ARRIVED, PaymentStatus.PAID);

        assertThatThrownBy(() -> appointmentService.cancelMyAppointment(
                userId, appointment.getId(), REASON))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Paid appointments cannot be cancelled");

        verify(appointment, never()).cancelForPatient(any(), any());
    }

    @Test
    void onlineBookingUsesTheSameThreeHourCancellationCutoff() {
        Appointment appointment = bookedPendingAppointment(
                AppointmentStatus.BOOKED, PaymentStatus.PENDING);
        when(appointment.getSession().getConsultationType())
                .thenReturn(ConsultationType.ONLINE);
        AppointmentService atDeadline = serviceAt(
                Instant.parse("2026-11-27T04:30:00Z")
        );

        assertThatCode(() -> atDeadline.cancelMyAppointment(
                userId, appointment.getId(), REASON))
                .doesNotThrowAnyException();

        AppointmentService afterDeadline = serviceAt(
                Instant.parse("2026-11-27T04:31:00Z")
        );
        assertThatThrownBy(() -> afterDeadline.cancelMyAppointment(
                userId, appointment.getId(), REASON))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("at least 3 hours before");
    }

    @Test
    void alreadyCancelledAppointmentIsRejectedWithoutRecancellation() {
        Appointment appointment = bookedPendingAppointment(
                AppointmentStatus.CANCELLED, PaymentStatus.PENDING);

        assertThatThrownBy(() -> appointmentService.cancelMyAppointment(
                userId, appointment.getId(), REASON))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already cancelled");

        verify(appointmentRepository, never()).saveAndFlush(any(Appointment.class));
    }

    @Test
    void onlyBookedAppointmentsCanBeCancelledByThePatient() {
        Appointment appointment = bookedPendingAppointment(
                AppointmentStatus.COMPLETED, PaymentStatus.PENDING);

        assertThatThrownBy(() -> appointmentService.cancelMyAppointment(
                userId, appointment.getId(), REASON))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Completed or missed");

        verify(appointmentRepository, never()).saveAndFlush(any(Appointment.class));
    }

    @Test
    void cancellationRequiresAReason() {
        Appointment appointment = bookedPendingAppointment(
                AppointmentStatus.BOOKED, PaymentStatus.PENDING);

        assertThatThrownBy(() -> appointmentService.cancelMyAppointment(
                userId, appointment.getId(), "   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reason is required");

        verify(appointmentRepository, never()).saveAndFlush(any(Appointment.class));
    }
}
