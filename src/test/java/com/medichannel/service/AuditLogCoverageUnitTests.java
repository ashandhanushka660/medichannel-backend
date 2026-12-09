package com.medichannel.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.Column;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.medichannel.controller.AuditLogController;
import com.medichannel.dto.appointment.AppointmentBookingRequest;
import com.medichannel.dto.auth.LoginRequest;
import com.medichannel.dto.auth.RegisterRequest;
import com.medichannel.dto.notice.NoticeRequest;
import com.medichannel.dto.session.DoctorSessionRequest;
import com.medichannel.entity.Appointment;
import com.medichannel.entity.AuditLog;
import com.medichannel.entity.ConsultationSummary;
import com.medichannel.entity.Doctor;
import com.medichannel.entity.DoctorSession;
import com.medichannel.entity.Notice;
import com.medichannel.entity.Patient;
import com.medichannel.entity.Review;
import com.medichannel.entity.Role;
import com.medichannel.entity.Room;
import com.medichannel.entity.Specialisation;
import com.medichannel.entity.User;
import com.medichannel.enums.AppointmentStatus;
import com.medichannel.enums.ConsultationPeriod;
import com.medichannel.enums.ConsultationType;
import com.medichannel.enums.RoomType;
import com.medichannel.exception.InvalidCredentialsException;
import com.medichannel.repository.AppointmentRepository;
import com.medichannel.repository.AuditLogRepository;
import com.medichannel.repository.ChatMessageRepository;
import com.medichannel.repository.ConsultationSummaryRepository;
import com.medichannel.repository.DoctorRepository;
import com.medichannel.repository.DoctorSessionRepository;
import com.medichannel.repository.NoticeRepository;
import com.medichannel.repository.NotificationRepository;
import com.medichannel.repository.PatientRepository;
import com.medichannel.repository.PaymentRepository;
import com.medichannel.repository.ReviewRepository;
import com.medichannel.repository.RoleRepository;
import com.medichannel.repository.RoomRepository;
import com.medichannel.repository.UserRepository;
import com.medichannel.security.JwtService;
import com.medichannel.security.PatientDataProtectionService;

class AuditLogCoverageUnitTests {

    private AuditLogRepository auditLogRepository;
    private UserRepository userRepository;
    private AuditLogService auditLogService;
    private List<AuditLog> savedLogs;

    @BeforeEach
    void setUp() {
        auditLogRepository = mock(AuditLogRepository.class);
        userRepository = mock(UserRepository.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<SimpMessagingTemplate> provider = mock(ObjectProvider.class);
        savedLogs = new ArrayList<>();

        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(invocation -> {
            AuditLog log = invocation.getArgument(0);
            ReflectionTestUtils.setField(log, "id", UUID.randomUUID());
            if (log.getCreatedAt() == null) {
                ReflectionTestUtils.setField(log, "createdAt", Instant.now());
            }
            if (log.getIpAddress() == null || log.getIpAddress().isBlank()) {
                ReflectionTestUtils.setField(log, "ipAddress", "unknown");
            }
            savedLogs.add(log);
            return log;
        });

        auditLogService = new AuditLogService(
                auditLogRepository,
                provider,
                userRepository,
                "127.0.0.1,::1"
        );

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.42");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    private User createUser(UUID id, String roleName, String email, String passwordHash) {
        Role role = new Role(roleName, roleName + " role");
        User user = new User(role, email, passwordHash);
        user.activateByAdministrator();
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    // ------------------------------------------------------------------
    // 1-2. Login success & failed login
    // ------------------------------------------------------------------

    @Test
    @DisplayName("1-2. Successful and failed logins record actor, role, timestamp, IP, and no credentials")
    void loginSuccessAndFailureAreAudited() {
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        UUID userId = UUID.randomUUID();
        User user = createUser(userId, "CUSTOMER", "patient@clinic.lk", encoder.encode("StrongPass123!"));

        RoleRepository roleRepository = mock(RoleRepository.class);
        JwtService jwtService = mock(JwtService.class);
        LoginAttemptService loginAttemptService = mock(LoginAttemptService.class);
        when(jwtService.generateAccessToken(any(), anyString(), anyString(), any(Integer.class)))
                .thenReturn("jwt-secret-token-value");
        when(jwtService.getAccessTokenLifetimeSeconds()).thenReturn(3600L);
        when(loginAttemptService.findUserForLogin("patient@clinic.lk")).thenReturn(Optional.of(user));
        when(loginAttemptService.findUserForLogin("missing@clinic.lk")).thenReturn(Optional.empty());
        when(loginAttemptService.recordSuccessfulAttempt("patient@clinic.lk")).thenReturn(user);
        when(userRepository.findByIdWithRole(userId)).thenReturn(Optional.of(user));

        AuthService authService = new AuthService(
                userRepository, roleRepository, encoder, jwtService, loginAttemptService, true
        );
        ReflectionTestUtils.setField(authService, "auditLogService", auditLogService);

        // Success
        authService.login(new LoginRequest("patient@clinic.lk", "StrongPass123!"));
        // Wrong password
        assertThrows(InvalidCredentialsException.class, () ->
                authService.login(new LoginRequest("patient@clinic.lk", "WrongPass999!")));
        // Unknown email
        assertThrows(InvalidCredentialsException.class, () ->
                authService.login(new LoginRequest("missing@clinic.lk", "AnyPass123!")));

        assertEquals(3, savedLogs.size());

        AuditLog success = savedLogs.get(0);
        assertEquals("LOGIN_SUCCESS", success.getAction());
        assertEquals(userId, success.getUserId());
        assertEquals("CUSTOMER", success.getUserRole());
        assertEquals("198.51.100.42", success.getIpAddress());
        assertNotNull(success.getCreatedAt());
        assertFalse(success.getDetails().contains("StrongPass123!"));
        assertFalse(success.getDetails().contains("jwt-secret-token-value"));
        assertFalse(success.getDetails().contains("patient@clinic.lk"));

        AuditLog wrongPass = savedLogs.get(1);
        assertEquals("LOGIN_FAILED", wrongPass.getAction());
        assertEquals(userId, wrongPass.getUserId());
        assertEquals("198.51.100.42", wrongPass.getIpAddress());
        assertFalse(wrongPass.getDetails().contains("WrongPass999!"));

        AuditLog unknownUser = savedLogs.get(2);
        assertEquals("LOGIN_FAILED", unknownUser.getAction());
        assertNull(unknownUser.getUserId());
        assertEquals("198.51.100.42", unknownUser.getIpAddress());
        assertFalse(unknownUser.getDetails().contains("missing@clinic.lk"));
    }

    // ------------------------------------------------------------------
    // 3-5, 18. Account creation, update, activation, deactivation, password change
    // ------------------------------------------------------------------

    @Test
    @DisplayName("3 & 18. Customer registration, password change, and logout are audited without secrets")
    void registrationPasswordChangeAndLogoutAreAudited() {
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        Role customerRole = new Role("CUSTOMER", "Customer role");
        RoleRepository roleRepository = mock(RoleRepository.class);
        when(roleRepository.findByName("CUSTOMER")).thenReturn(Optional.of(customerRole));
        when(userRepository.existsByEmail("newpatient@clinic.lk")).thenReturn(false);

        UUID newUserId = UUID.randomUUID();
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) ReflectionTestUtils.setField(u, "id", newUserId);
            return u;
        });
        when(userRepository.findByIdWithRole(newUserId))
                .thenReturn(Optional.of(createUser(newUserId, "CUSTOMER", "newpatient@clinic.lk", "hash")));

        AuthService authService = new AuthService(
                userRepository, roleRepository, encoder, mock(JwtService.class), mock(LoginAttemptService.class), true
        );
        ReflectionTestUtils.setField(authService, "auditLogService", auditLogService);

        authService.registerCustomer(new RegisterRequest(
                "newpatient@clinic.lk", "SecurePass123!", "SecurePass123!"
        ));

        User existing = createUser(newUserId, "CUSTOMER", "newpatient@clinic.lk", encoder.encode("OldPass123!"));
        when(userRepository.findByEmail("newpatient@clinic.lk")).thenReturn(Optional.of(existing));
        when(userRepository.findById(newUserId)).thenReturn(Optional.of(existing));

        authService.changePassword("newpatient@clinic.lk", "OldPass123!", "NewPass456!", "NewPass456!");
        authService.logout(newUserId);

        assertEquals(3, savedLogs.size());
        assertEquals("Account created (CUSTOMER)", savedLogs.get(0).getAction());
        assertEquals(newUserId, savedLogs.get(0).getUserId());
        assertEquals("198.51.100.42", savedLogs.get(0).getIpAddress());
        assertFalse(savedLogs.get(0).getDetails().contains("SecurePass123!"));

        assertEquals("PASSWORD_CHANGED", savedLogs.get(1).getAction());
        assertFalse(savedLogs.get(1).getDetails().contains("NewPass456!"));

        assertEquals("LOGOUT", savedLogs.get(2).getAction());
    }

    @Test
    @DisplayName("4-5. Admin account update, activation, suspension, disable, and unlock are audited")
    void adminAccountLifecycleActionsAreAudited() {
        UUID adminId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        User admin = createUser(adminId, "ADMIN", "admin@clinic.lk", "hash");
        User target = createUser(targetId, "MANAGER", "manager@clinic.lk", "hash");

        when(userRepository.findById(adminId)).thenReturn(Optional.of(admin));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(userRepository.findByEmail("admin@clinic.lk")).thenReturn(Optional.of(admin));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminService adminService = new AdminService(
                userRepository,
                mock(DoctorRepository.class),
                mock(PatientRepository.class),
                mock(AppointmentRepository.class),
                mock(PaymentRepository.class),
                mock(RoleRepository.class),
                mock(AppointmentService.class),
                mock(NotificationService.class),
                mock(PatientDataProtectionService.class),
                mock(PasswordEncoder.class),
                auditLogService
        );

        adminService.suspendUser(adminId, targetId);
        adminService.activateUser(adminId, targetId);
        adminService.disableUser(adminId, targetId);
        adminService.unlockUser(adminId, targetId);

        assertEquals(4, savedLogs.size());
        assertEquals("Account suspended", savedLogs.get(0).getAction());
        assertEquals("Account activated", savedLogs.get(1).getAction());
        assertEquals("Account disabled", savedLogs.get(2).getAction());
        assertEquals("Account unlocked", savedLogs.get(3).getAction());
        for (AuditLog log : savedLogs) {
            assertEquals(adminId, log.getUserId());
            assertEquals("ADMIN", log.getUserRole());
            assertEquals("198.51.100.42", log.getIpAddress());
            assertNotNull(log.getCreatedAt());
        }
    }

    // ------------------------------------------------------------------
    // 6-7. Appointment creation & cancellation (no medical text)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("6-7. Appointment creation and cancellation are audited without clinical reason text")
    void appointmentCreationAndCancellationAreAuditedPrivately() {
        UUID patientUserId = UUID.randomUUID();
        User patientUser = createUser(patientUserId, "CUSTOMER", "p@clinic.lk", "hash");
        when(userRepository.findByIdWithRole(patientUserId)).thenReturn(Optional.of(patientUser));
        Patient patient = new Patient(patientUser, "encFirst", "encLast", null, null, null, null);
        ReflectionTestUtils.setField(patient, "id", UUID.randomUUID());

        Doctor doctor = new Doctor(
                createUser(UUID.randomUUID(), "DOCTOR", "d@clinic.lk", "hash"),
                new Specialisation("Cardiology", "Heart care"), "Nimal", "Silva", "SLMC-100", "MD", null, java.math.BigDecimal.TEN
        );
        Room room = new Room("101", "Room 101", "Floor 1", RoomType.CONSULTATION, 30);
        DoctorSession session = new DoctorSession(
                doctor, room, LocalDate.of(2099, 5, 10),
                LocalTime.of(7, 0), LocalTime.of(12, 30), ConsultationType.PHYSICAL, 30
        );
        session.updateSchedulingDetails(5, java.math.BigDecimal.TEN);
        session.open();
        UUID sessionId = UUID.randomUUID();
        ReflectionTestUtils.setField(session, "id", sessionId);

        AppointmentRepository appointmentRepository = mock(AppointmentRepository.class);
        PatientRepository patientRepository = mock(PatientRepository.class);
        DoctorSessionRepository sessionRepository = mock(DoctorSessionRepository.class);
        PatientDataProtectionService dataProtection = mock(PatientDataProtectionService.class);
        when(dataProtection.encrypt(anyString())).thenAnswer(inv -> "ENC(" + inv.getArgument(0) + ")");
        when(dataProtection.decrypt(anyString())).thenReturn("decrypted");

        when(patientRepository.findByUserId(patientUserId)).thenReturn(Optional.of(patient));
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(appointmentRepository.existsBySession_IdAndPatient_IdAndStatusIn(any(), any(), any())).thenReturn(false);

        UUID apptId = UUID.randomUUID();
        when(appointmentRepository.saveAndFlush(any(Appointment.class))).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            if (a.getId() == null) ReflectionTestUtils.setField(a, "id", apptId);
            if (a.getAppointmentNumber() == null) ReflectionTestUtils.setField(a, "appointmentNumber", 1);
            return a;
        });

        SessionQueueService queueService = mock(SessionQueueService.class);
        when(queueService.buildSummary(any())).thenReturn(new com.medichannel.dto.queue.SessionQueueSummary(
                sessionId, null, 1, 29, 29, 30,
                com.medichannel.enums.SessionStatus.OPEN, Instant.now()
        ));

        Clock fixedClock = Clock.fixed(Instant.parse("2099-05-01T08:00:00Z"), ZoneId.of("Asia/Colombo"));
        RefundService refundService = mock(RefundService.class);
        when(refundService.netPaid(any())).thenReturn(BigDecimal.ZERO);
        when(refundService.financialSummary(any())).thenReturn(
                new RefundService.FinancialSummary(
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        null
                )
        );
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepository, sessionRepository, patientRepository,
                userRepository, mock(NotificationRepository.class), dataProtection,
                mock(RoleRepository.class), mock(PasswordEncoder.class),
                mock(NotificationService.class), mock(AppointmentAccessPolicy.class),
                queueService, auditLogService, refundService, fixedClock
        );

        String secretSymptom = "Severe chest pain and palpitations";
        appointmentService.book(patientUserId, new AppointmentBookingRequest(
                sessionId, secretSymptom, ConsultationPeriod.MORNING
        ));

        Appointment persisted = new Appointment(session, patient, "ENC(" + secretSymptom + ")");
        ReflectionTestUtils.setField(persisted, "id", apptId);
        ReflectionTestUtils.setField(persisted, "appointmentNumber", 1);
        when(appointmentRepository.findByIdAndPatient_User_Id(apptId, patientUserId))
                .thenReturn(Optional.of(persisted));

        String cancelReason = "Personal surgery rescheduled";
        appointmentService.cancelMyAppointment(patientUserId, apptId, cancelReason);

        assertEquals(2, savedLogs.size());
        AuditLog createdLog = savedLogs.get(0);
        assertEquals("APPOINTMENT_CREATED", createdLog.getAction());
        assertEquals(patientUserId, createdLog.getUserId());
        assertEquals("CUSTOMER", createdLog.getUserRole());
        assertEquals(apptId, createdLog.getAppointmentId());
        assertEquals("198.51.100.42", createdLog.getIpAddress());
        assertFalse(createdLog.getDetails().contains(secretSymptom));

        AuditLog cancelledLog = savedLogs.get(1);
        assertEquals("APPOINTMENT_CANCELLED", cancelledLog.getAction());
        assertEquals(patientUserId, cancelledLog.getUserId());
        assertEquals(apptId, cancelledLog.getAppointmentId());
        assertFalse(cancelledLog.getDetails().contains(cancelReason));
    }

    // ------------------------------------------------------------------
    // 8-9. Doctor-session creation & cancellation use real IP
    // ------------------------------------------------------------------

    @Test
    @DisplayName("8-9. Session creation and cancellation log real IP instead of hardcoded 10.0.4.18")
    void sessionCreateAndCancelUseRealIp() {
        UUID doctorId = UUID.randomUUID();
        Doctor doctor = new Doctor(
                createUser(UUID.randomUUID(), "DOCTOR", "doc@clinic.lk", "hash"),
                new Specialisation("General", "General medicine"), "Kamal", "Perera", "SLMC-200", "MBBS", null, java.math.BigDecimal.TEN
        );
        ReflectionTestUtils.setField(doctor, "id", doctorId);
        UUID roomId = UUID.randomUUID();
        Room room = new Room("102", "Room 102", "Floor 1", RoomType.CONSULTATION, 30);
        ReflectionTestUtils.setField(room, "id", roomId);

        DoctorRepository doctorRepository = mock(DoctorRepository.class);
        RoomRepository roomRepository = mock(RoomRepository.class);
        DoctorSessionRepository sessionRepository = mock(DoctorSessionRepository.class);
        AppointmentRepository appointmentRepository = mock(AppointmentRepository.class);

        when(doctorRepository.findPublicDoctorById(doctorId)).thenReturn(Optional.of(doctor));
        when(roomRepository.findById(roomId)).thenReturn(Optional.of(room));
        when(sessionRepository.saveAndFlush(any(DoctorSession.class))).thenAnswer(inv -> {
            DoctorSession s = inv.getArgument(0);
            if (s.getId() == null) ReflectionTestUtils.setField(s, "id", UUID.randomUUID());
            return s;
        });

        Clock fixedClock = Clock.fixed(Instant.parse("2099-05-01T08:00:00Z"), ZoneId.of("Asia/Colombo"));
        DoctorSessionService service = new DoctorSessionService(
                sessionRepository, doctorRepository, roomRepository, appointmentRepository,
                mock(SessionQueueService.class), auditLogService, mock(NotificationService.class),
                fixedClock, userRepository, mock(PatientDataProtectionService.class)
        );

        DoctorSession created = new DoctorSession(
                doctor, room, LocalDate.of(2099, 5, 10),
                LocalTime.of(7, 0), LocalTime.of(12, 30), ConsultationType.PHYSICAL, 30
        );
        created.open();
        UUID sessionId = UUID.randomUUID();
        ReflectionTestUtils.setField(created, "id", sessionId);
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(created));

        service.createSession(new DoctorSessionRequest(
                doctorId, roomId, LocalDate.of(2099, 5, 10),
                LocalTime.of(7, 0), LocalTime.of(12, 30), ConsultationType.PHYSICAL, 30, 5, java.math.BigDecimal.TEN
        ));
        service.cancelSession(sessionId, UUID.randomUUID(), "MANAGER", "Doctor unavailable");

        assertEquals(2, savedLogs.size());
        assertEquals("Session created", savedLogs.get(0).getAction());
        assertEquals("198.51.100.42", savedLogs.get(0).getIpAddress());
        assertEquals("Session cancelled", savedLogs.get(1).getAction());
        assertEquals("198.51.100.42", savedLogs.get(1).getIpAddress());
    }

    // ------------------------------------------------------------------
    // 10. Consultation-record opening (Summary & Chat history for Patient & Doctor)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("10. Consultation summary and chat history openings are audited for patient & doctor with no medical text")
    void consultationRecordOpeningAuditedWithoutClinicalContent() {
        UUID patientUserId = UUID.randomUUID();
        UUID doctorUserId = UUID.randomUUID();
        UUID apptId = UUID.randomUUID();

        User patientUser = createUser(patientUserId, "CUSTOMER", "p@clinic.lk", "hash");
        User doctorUser = createUser(doctorUserId, "DOCTOR", "d@clinic.lk", "hash");
        when(userRepository.findByIdWithRole(patientUserId)).thenReturn(Optional.of(patientUser));
        when(userRepository.findByIdWithRole(doctorUserId)).thenReturn(Optional.of(doctorUser));

        Patient patient = new Patient(patientUser, "F", "L", null, null, null, null);
        Doctor doctor = new Doctor(doctorUser, new Specialisation("Cardiology", "Heart care"), "N", "S", "SLMC-1", "MD", null, java.math.BigDecimal.TEN);
        Room room = new Room("101", "Room", "Floor 1", RoomType.CONSULTATION, 30);
        DoctorSession session = new DoctorSession(doctor, room, LocalDate.of(2099, 5, 10), LocalTime.of(7, 0), LocalTime.of(11, 0), ConsultationType.PHYSICAL, 30);
        Appointment appt = new Appointment(session, patient, "ENC(reason)");
        ReflectionTestUtils.setField(appt, "id", apptId);
        ReflectionTestUtils.setField(appt, "status", AppointmentStatus.COMPLETED);

        AppointmentRepository appointmentRepository = mock(AppointmentRepository.class);
        when(appointmentRepository.findById(apptId)).thenReturn(Optional.of(appt));

        AppointmentAccessPolicy accessPolicy = mock(AppointmentAccessPolicy.class);
        when(accessPolicy.isPatientOwner(appt, patientUserId)).thenReturn(true);
        when(accessPolicy.isAssignedDoctor(appt, doctorUserId)).thenReturn(true);

        ConsultationSummaryRepository summaryRepository = mock(ConsultationSummaryRepository.class);
        ConsultationSummary summary = new ConsultationSummary(
                appt, doctor, patient, LocalDate.of(2099, 5, 10),
                "ENC(Fever)", "ENC(Acute bronchitis)", "ENC(Rest 5 days)", "ENC(Amoxicillin 500mg)", "ENC(Follow up)", null
        );
        when(summaryRepository.findByAppointment_Id(apptId)).thenReturn(Optional.of(summary));

        PatientDataProtectionService dataProtection = mock(PatientDataProtectionService.class);
        when(dataProtection.decrypt("ENC(Fever)")).thenReturn("Fever");
        when(dataProtection.decrypt("ENC(Acute bronchitis)")).thenReturn("Acute bronchitis");
        when(dataProtection.decrypt("ENC(Amoxicillin 500mg)")).thenReturn("Amoxicillin 500mg");
        when(dataProtection.decrypt("ENC(Rest 5 days)")).thenReturn("Rest 5 days");
        when(dataProtection.decrypt("ENC(Follow up)")).thenReturn("Follow up");

        ConsultationSummaryService summaryService = new ConsultationSummaryService(
                summaryRepository, appointmentRepository, accessPolicy, dataProtection,
                mock(NotificationService.class), auditLogService
        );

        summaryService.get(patientUserId, "CUSTOMER", apptId);
        summaryService.get(doctorUserId, "DOCTOR", apptId);

        ChatMessageRepository chatRepo = mock(ChatMessageRepository.class);
        when(chatRepo.findByAppointment_Id(any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        ChatService chatService = new ChatService(
                chatRepo, appointmentRepository, userRepository,
                mock(PatientRepository.class), mock(DoctorRepository.class),
                dataProtection, accessPolicy, mock(NotificationService.class),
                auditLogService, Clock.systemUTC()
        );

        chatService.getHistory(apptId, patientUserId, 50);
        chatService.getHistory(apptId, doctorUserId, 50);

        assertEquals(4, savedLogs.size());
        assertEquals("CONSULTATION_SUMMARY_VIEWED", savedLogs.get(0).getAction());
        assertEquals(patientUserId, savedLogs.get(0).getUserId());
        assertEquals("CUSTOMER", savedLogs.get(0).getUserRole());
        assertEquals(apptId, savedLogs.get(0).getAppointmentId());
        assertFalse(savedLogs.get(0).getDetails().contains("Acute bronchitis"));

        assertEquals("CONSULTATION_SUMMARY_VIEWED", savedLogs.get(1).getAction());
        assertEquals(doctorUserId, savedLogs.get(1).getUserId());
        assertEquals("DOCTOR", savedLogs.get(1).getUserRole());

        assertEquals("CHAT_HISTORY_VIEWED", savedLogs.get(2).getAction());
        assertEquals(patientUserId, savedLogs.get(2).getUserId());

        assertEquals("CHAT_HISTORY_VIEWED", savedLogs.get(3).getAction());
        assertEquals(doctorUserId, savedLogs.get(3).getUserId());
    }

    // ------------------------------------------------------------------
    // 11-12. Notice mutations & Review moderation
    // ------------------------------------------------------------------

    @Test
    @DisplayName("11-12. Notice mutations and review moderation events are audited")
    void noticeAndReviewEventsAreAudited() {
        UUID managerId = UUID.randomUUID();
        User manager = createUser(managerId, "MANAGER", "mgr@clinic.lk", "hash");
        when(userRepository.findById(managerId)).thenReturn(Optional.of(manager));
        when(userRepository.findByEmail("mgr@clinic.lk")).thenReturn(Optional.of(manager));

        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        Notice notice = new Notice("Clinic Hours", "Open 7am", manager);
        UUID noticeId = UUID.randomUUID();
        ReflectionTestUtils.setField(notice, "id", noticeId);
        when(noticeRepository.save(any(Notice.class))).thenReturn(notice);
        when(noticeRepository.findById(noticeId)).thenReturn(Optional.of(notice));

        NoticeService noticeService = new NoticeService(noticeRepository, userRepository, auditLogService);
        noticeService.create(managerId, new NoticeRequest("Clinic Hours", "Open 7am", false), null);
        noticeService.update(noticeId, new NoticeRequest("Clinic Hours", "Open 7am", true), managerId, null);
        noticeService.setPublished(noticeId, true, managerId, null);
        noticeService.setPublished(noticeId, false, managerId, null);
        noticeService.delete(noticeId, managerId, null);

        ReviewRepository reviewRepository = mock(ReviewRepository.class);
        UUID reviewId = UUID.randomUUID();
        Review review = mock(Review.class);
        Appointment revAppt = mock(Appointment.class);
        when(revAppt.getId()).thenReturn(UUID.randomUUID());
        when(review.getId()).thenReturn(reviewId);
        when(review.getAppointment()).thenReturn(revAppt);
        when(review.getDoctor()).thenReturn(new Doctor(
                createUser(UUID.randomUUID(), "DOCTOR", "d2@clinic.lk", "hash"),
                new Specialisation("ENT", "Ear nose throat"), "A", "B", "SLMC-9", "MD", null, java.math.BigDecimal.TEN
        ));
        when(review.getPatient()).thenReturn(new Patient(
                createUser(UUID.randomUUID(), "CUSTOMER", "c2@clinic.lk", "hash"),
                "E1", "E2", null, null, null, null
        ));
        when(reviewRepository.findById(reviewId)).thenReturn(Optional.of(review));

        ReviewService reviewService = new ReviewService(
                reviewRepository, mock(AppointmentRepository.class),
                mock(ConsultationSummaryRepository.class), mock(DoctorRepository.class),
                mock(AppointmentAccessPolicy.class), mock(NotificationService.class),
                auditLogService, userRepository
        );
        reviewService.moderate(reviewId, true, managerId, null);
        reviewService.moderate(reviewId, false, managerId, null);

        assertEquals(7, savedLogs.size());
        assertEquals("NOTICE_CREATED", savedLogs.get(0).getAction());
        assertEquals("NOTICE_UPDATED", savedLogs.get(1).getAction());
        assertEquals("NOTICE_PUBLISHED", savedLogs.get(2).getAction());
        assertEquals("NOTICE_WITHDRAWN", savedLogs.get(3).getAction());
        assertEquals("NOTICE_DELETED", savedLogs.get(4).getAction());
        assertEquals("FEEDBACK_APPROVED", savedLogs.get(5).getAction());
        assertEquals("FEEDBACK_HIDDEN", savedLogs.get(6).getAction());
        for (AuditLog log : savedLogs) {
            assertEquals(managerId, log.getUserId());
            assertEquals("MANAGER", log.getUserRole());
            assertEquals("198.51.100.42", log.getIpAddress());
        }
    }

    // ------------------------------------------------------------------
    // 19-21. Immutability & Admin-only access
    // ------------------------------------------------------------------

    @Test
    @DisplayName("19-21. AuditLog entity is non-updatable, controller is read-only ADMIN, and V19 SQL installs immutability triggers")
    void auditImmutabilityAndAdminOnlyAccessAreEnforced() throws Exception {
        for (Field field : AuditLog.class.getDeclaredFields()) {
            Column col = field.getAnnotation(Column.class);
            if (col != null) {
                assertFalse(col.updatable(), "AuditLog column " + field.getName() + " must be updatable=false");
            }
        }

        for (Method m : AuditLogController.class.getDeclaredMethods()) {
            assertNull(m.getAnnotation(PostMapping.class));
            assertNull(m.getAnnotation(PutMapping.class));
            assertNull(m.getAnnotation(PatchMapping.class));
            assertNull(m.getAnnotation(DeleteMapping.class));
            if (m.getAnnotation(GetMapping.class) != null) {
                PreAuthorize auth = m.getAnnotation(PreAuthorize.class);
                assertNotNull(auth);
                assertEquals("hasRole('ADMIN')", auth.value());
            }
        }

        String v19 = Files.readString(Path.of("src/main/resources/db/migration/V19__audit_trail_hardening.sql"));
        assertTrue(v19.contains("BEFORE UPDATE ON audit_logs"));
        assertTrue(v19.contains("BEFORE DELETE ON audit_logs"));
        assertTrue(v19.contains("BEFORE TRUNCATE ON audit_logs"));
        assertTrue(v19.contains("audit_logs is append-only"));
    }
}
