package com.medichannel.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.medichannel.dto.session.DoctorDayScheduleRequest;
import com.medichannel.entity.Doctor;
import com.medichannel.entity.DoctorSession;
import com.medichannel.entity.Specialisation;
import com.medichannel.enums.ConsultationType;
import com.medichannel.enums.SessionCoverage;
import com.medichannel.enums.SessionStatus;
import com.medichannel.exception.ConflictException;
import com.medichannel.repository.AppointmentRepository;
import com.medichannel.repository.DoctorRepository;
import com.medichannel.repository.DoctorSessionRepository;
import com.medichannel.repository.RoomRepository;
import com.medichannel.repository.UserRepository;
import com.medichannel.security.PatientDataProtectionService;

class DoctorDayScheduleUnitTests {

    private static final UUID DOCTOR_ID = UUID.randomUUID();
    private static final LocalDate SESSION_DATE = LocalDate.of(2027, 1, 5);

    private DoctorSessionRepository sessionRepository;
    private Doctor doctor;
    private DoctorSessionService service;

    @BeforeEach
    void setUp() {
        sessionRepository = mock(DoctorSessionRepository.class);
        DoctorRepository doctorRepository = mock(DoctorRepository.class);
        RoomRepository roomRepository = mock(RoomRepository.class);
        AppointmentRepository appointmentRepository =
                mock(AppointmentRepository.class);
        doctor = mock(Doctor.class);
        Specialisation specialisation = mock(Specialisation.class);

        when(doctor.getId()).thenReturn(DOCTOR_ID);
        when(doctor.getFirstName()).thenReturn("Amaya");
        when(doctor.getLastName()).thenReturn("Fernando");
        when(doctor.getSpecialisation()).thenReturn(specialisation);
        when(specialisation.getName()).thenReturn("Cardiology");
        when(doctorRepository.findPublicDoctorById(DOCTOR_ID))
                .thenReturn(Optional.of(doctor));
        when(sessionRepository.findByDoctor_IdAndSessionDate(
                DOCTOR_ID,
                SESSION_DATE
        )).thenReturn(List.of());
        when(sessionRepository.saveAndFlush(any(DoctorSession.class)))
                .thenAnswer(invocation -> {
                    DoctorSession session = invocation.getArgument(0);
                    ReflectionTestUtils.setField(
                            session,
                            "id",
                            UUID.randomUUID()
                    );
                    return session;
                });

        service = new DoctorSessionService(
                sessionRepository,
                doctorRepository,
                roomRepository,
                appointmentRepository,
                mock(SessionQueueService.class),
                mock(AuditLogService.class),
                mock(NotificationService.class),
                Clock.fixed(
                        Instant.parse("2026-12-10T00:00:00Z"),
                        ZoneOffset.UTC
                ),
                mock(UserRepository.class),
                mock(PatientDataProtectionService.class)
        );
    }

    @Test
    void fullDayCreatesMorningAndAfternoonSessions() {
        List<?> created = service.createDaySchedule(request(SessionCoverage.FULL_DAY));

        assertEquals(2, created.size());
        ArgumentCaptor<DoctorSession> captor =
                ArgumentCaptor.forClass(DoctorSession.class);
        verify(sessionRepository, times(2)).saveAndFlush(captor.capture());
        assertEquals(
                List.of(LocalTime.of(7, 0), LocalTime.of(13, 30)),
                captor.getAllValues().stream()
                        .map(DoctorSession::getStartTime)
                        .toList()
        );
    }

    @Test
    void fullDayFillsTheAfternoonWhenMorningAlreadyExists() {
        DoctorSession morning = existingSession(
                LocalTime.of(7, 0),
                LocalTime.of(12, 30)
        );
        when(sessionRepository.findByDoctor_IdAndSessionDate(
                DOCTOR_ID,
                SESSION_DATE
        )).thenReturn(List.of(morning));

        List<?> created = service.createDaySchedule(request(SessionCoverage.FULL_DAY));

        assertEquals(1, created.size());
        ArgumentCaptor<DoctorSession> captor =
                ArgumentCaptor.forClass(DoctorSession.class);
        verify(sessionRepository).saveAndFlush(captor.capture());
        assertEquals(LocalTime.of(13, 30), captor.getValue().getStartTime());
    }

    @Test
    void afternoonHalfDayCreatesOnlyAfternoonSession() {
        List<?> created = service.createDaySchedule(
                request(SessionCoverage.AFTERNOON_ONLY)
        );

        assertEquals(1, created.size());
        ArgumentCaptor<DoctorSession> captor =
                ArgumentCaptor.forClass(DoctorSession.class);
        verify(sessionRepository).saveAndFlush(captor.capture());
        assertEquals(LocalTime.of(13, 30), captor.getValue().getStartTime());
    }

    @Test
    void halfDayCannotLeaveAnExistingOtherPeriodActive() {
        DoctorSession afternoon = existingSession(
                LocalTime.of(13, 30),
                LocalTime.of(15, 0)
        );
        when(sessionRepository.findByDoctor_IdAndSessionDate(
                DOCTOR_ID,
                SESSION_DATE
        )).thenReturn(List.of(afternoon));

        assertThrows(
                ConflictException.class,
                () -> service.createDaySchedule(
                        request(SessionCoverage.MORNING_ONLY)
                )
        );
        verify(sessionRepository, never()).saveAndFlush(any(DoctorSession.class));
    }

    private DoctorDayScheduleRequest request(SessionCoverage coverage) {
        return new DoctorDayScheduleRequest(
                DOCTOR_ID,
                null,
                SESSION_DATE,
                ConsultationType.ONLINE,
                coverage,
                30,
                5,
                new BigDecimal("2500.00")
        );
    }

    private DoctorSession existingSession(LocalTime start, LocalTime end) {
        DoctorSession session = mock(DoctorSession.class);
        when(session.getStatus()).thenReturn(SessionStatus.OPEN);
        when(session.getStartTime()).thenReturn(start);
        when(session.getEndTime()).thenReturn(end);
        return session;
    }
}
