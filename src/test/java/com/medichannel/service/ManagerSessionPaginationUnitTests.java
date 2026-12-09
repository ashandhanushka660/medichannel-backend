package com.medichannel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

import com.medichannel.config.ClinicSchedule;
import com.medichannel.dto.common.PagedResponse;
import com.medichannel.dto.queue.SessionQueueSummary;
import com.medichannel.dto.session.ManagerSessionResponse;
import com.medichannel.entity.Doctor;
import com.medichannel.entity.DoctorSession;
import com.medichannel.entity.Role;
import com.medichannel.entity.Room;
import com.medichannel.entity.Specialisation;
import com.medichannel.entity.User;
import com.medichannel.enums.ConsultationType;
import com.medichannel.enums.RoomType;
import com.medichannel.enums.SessionStatus;
import com.medichannel.repository.AppointmentRepository;
import com.medichannel.repository.AppointmentRepository.SessionActiveCount;
import com.medichannel.repository.DoctorAvailabilityBlockRepository;
import com.medichannel.repository.DoctorRepository;
import com.medichannel.repository.DoctorSessionRepository;
import com.medichannel.repository.RoomRepository;
import com.medichannel.repository.UserRepository;
import com.medichannel.security.PatientDataProtectionService;

public class ManagerSessionPaginationUnitTests {

    private DoctorSessionRepository doctorSessionRepository;
    private DoctorRepository doctorRepository;
    private RoomRepository roomRepository;
    private AppointmentRepository appointmentRepository;
    private SessionQueueService sessionQueueService;
    private AuditLogService auditLogService;
    private NotificationService notificationService;
    private Clock clock;
    private UserRepository userRepository;
    private PatientDataProtectionService dataProtectionService;
    private DoctorSessionService doctorSessionService;

    private Doctor doctor;
    private Room room;

    @BeforeEach
    void setUp() throws Exception {
        doctorSessionRepository = mock(DoctorSessionRepository.class);
        doctorRepository = mock(DoctorRepository.class);
        roomRepository = mock(RoomRepository.class);
        appointmentRepository = mock(AppointmentRepository.class);
        sessionQueueService = mock(SessionQueueService.class);
        auditLogService = mock(AuditLogService.class);
        notificationService = mock(NotificationService.class);
        clock = Clock.fixed(Instant.parse("2026-11-28T01:00:00Z"), ZoneId.of("Asia/Colombo"));
        userRepository = mock(UserRepository.class);
        dataProtectionService = mock(PatientDataProtectionService.class);

        doctorSessionService = new DoctorSessionService(
                doctorSessionRepository,
                doctorRepository,
                roomRepository,
                appointmentRepository,
                mock(DoctorAvailabilityBlockRepository.class),
                sessionQueueService,
                auditLogService,
                notificationService,
                clock,
                userRepository,
                dataProtectionService
        );

        Role docRole = new Role("DOCTOR", "Doctor");
        Specialisation cardiology = new Specialisation("Cardiology", "Heart care");
        setField(cardiology, "id", UUID.randomUUID());
        User user = new User(docRole, "doc@hospital.lk", "hash");
        setField(user, "id", UUID.randomUUID());
        doctor = new Doctor(
                user, cardiology, "Amal", "Perera", "SLMC-1001", "MD",
                "0771111111", new BigDecimal("2500.00")
        );
        setField(doctor, "id", UUID.randomUUID());
        setField(doctor, "available", true);

        room = new Room("101", "Ground Floor", "East", RoomType.CONSULTATION, 30);
        setField(room, "id", UUID.randomUUID());
    }

    private DoctorSession createSession(LocalDate date, SessionStatus status) throws Exception {
        DoctorSession session = new DoctorSession(
                doctor,
                room,
                date,
                ClinicSchedule.MORNING_START,
                ClinicSchedule.MORNING_END,
                ConsultationType.PHYSICAL,
                20
        );
        setField(session, "id", UUID.randomUUID());
        setField(session, "status", status);
        session.updateSchedulingDetails(ClinicSchedule.MINUTES_PER_PATIENT, new BigDecimal("2500.00"));
        return session;
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        Class<?> current = target.getClass();
        while (current != null) {
            try {
                Field field = current.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchFieldException(fieldName);
    }

    @Test
    @DisplayName("Manager sessions returns paged response with queue summaries")
    void returnsPagedManagerSessions() throws Exception {
        LocalDate today = LocalDate.of(2026, 11, 28);
        DoctorSession session = createSession(today, SessionStatus.IN_PROGRESS);
        Page<DoctorSession> page = new PageImpl<>(List.of(session), PageRequest.of(0, 25), 1);

        when(doctorSessionRepository.findManagerSessionsPage(
                eq(today), eq(today), eq(List.of(SessionStatus.values())), any(Pageable.class)
        )).thenReturn(page);

        SessionActiveCount activeCount = mock(SessionActiveCount.class);
        when(activeCount.getSessionId()).thenReturn(session.getId());
        when(activeCount.getActiveCount()).thenReturn(3L);
        when(appointmentRepository.countActiveBySessionIds(any(), any()))
                .thenReturn(List.of(activeCount));
        when(sessionQueueService.buildSummaries(any())).thenReturn(Map.of(
                session.getId(),
                new SessionQueueSummary(
                        session.getId(),
                        4,
                        5,
                        17,
                        17,
                        20,
                        SessionStatus.IN_PROGRESS,
                        Instant.parse("2026-11-28T01:00:00Z")
                )
        ));

        PagedResponse<ManagerSessionResponse> result = doctorSessionService.getManagerSessions(
                today, today, null, 0, 25
        );

        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(25);
        assertThat(result.content()).hasSize(1);
        ManagerSessionResponse row = result.content().get(0);
        assertThat(row.sessionId()).isEqualTo(session.getId());
        assertThat(row.status()).isEqualTo(SessionStatus.IN_PROGRESS);
        assertThat(row.remainingAppointments()).isEqualTo(17);
        assertThat(row.nowServing()).isEqualTo(4);
        assertThat(row.nextNumber()).isEqualTo(5);

        verify(doctorSessionRepository).findManagerSessionsPage(
                eq(today), eq(today), eq(List.of(SessionStatus.values())), eq(PageRequest.of(0, 25))
        );
    }

    @Test
    @DisplayName("Manager sessions query binds typed date comparisons only")
    void managerSessionQueryTypesOptionalDateParameters() throws Exception {
        Query query = DoctorSessionRepository.class
                .getMethod(
                        "findManagerSessionsPage",
                        LocalDate.class,
                        LocalDate.class,
                        Collection.class,
                        Pageable.class
                )
                .getAnnotation(Query.class);

        assertThat(query).isNotNull();
        assertThat(query.value())
                .contains("s.sessionDate >= :fromDate", "s.sessionDate <= :toDate");
        assertThat(query.countQuery())
                .contains("s.sessionDate >= :fromDate", "s.sessionDate <= :toDate");
        assertThat(query.value()).doesNotContain("IS NULL", "CAST(:fromDate", "CAST(:toDate");
        assertThat(query.countQuery()).doesNotContain("IS NULL", "CAST(:fromDate", "CAST(:toDate");
    }

    @Test
    @DisplayName("Manager sessions uses concrete bounds when dates are omitted")
    void usesConcreteBoundsForOmittedDates() {
        when(doctorSessionRepository.findManagerSessionsPage(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 25), 0));

        doctorSessionService.getManagerSessions(null, null, null, 0, 25);

        verify(doctorSessionRepository).findManagerSessionsPage(
                eq(LocalDate.of(1900, 1, 1)),
                eq(LocalDate.of(9999, 12, 31)),
                eq(List.of(SessionStatus.values())),
                eq(PageRequest.of(0, 25))
        );
    }

    @Test
    @DisplayName("Manager sessions rejects invalid pagination")
    void rejectsInvalidPagination() {
        assertThatThrownBy(() -> doctorSessionService.getManagerSessions(null, null, null, -1, 25))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> doctorSessionService.getManagerSessions(null, null, null, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> doctorSessionService.getManagerSessions(null, null, null, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Manager sessions swaps reversed date range")
    void swapsReversedDateRange() {
        LocalDate from = LocalDate.of(2026, 12, 7);
        LocalDate to = LocalDate.of(2026, 12, 1);
        when(doctorSessionRepository.findManagerSessionsPage(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 25), 0));

        doctorSessionService.getManagerSessions(from, to, null, 0, 25);

        verify(doctorSessionRepository).findManagerSessionsPage(
                eq(to), eq(from), eq(List.of(SessionStatus.values())), eq(PageRequest.of(0, 25))
        );
    }

    @Test
    @DisplayName("Manager sessions passes single status as typed collection")
    void passesSingleStatusAsTypedCollection() {
        LocalDate today = LocalDate.of(2026, 11, 28);
        when(doctorSessionRepository.findManagerSessionsPage(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 25), 0));

        doctorSessionService.getManagerSessions(today, today, SessionStatus.OPEN, 0, 25);

        verify(doctorSessionRepository).findManagerSessionsPage(
                eq(today), eq(today), eq(List.of(SessionStatus.OPEN)), eq(PageRequest.of(0, 25))
        );
    }
}
