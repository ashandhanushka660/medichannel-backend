package com.medichannel.repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.medichannel.entity.DoctorSession;
import com.medichannel.enums.AppointmentStatus;
import com.medichannel.enums.ConsultationType;
import com.medichannel.enums.SessionStatus;

public interface DoctorSessionRepository
        extends JpaRepository<DoctorSession, UUID> {

    List<DoctorSession> findByDoctorIdAndSessionDateAndStatus(
            UUID doctorId,
            LocalDate date,
            SessionStatus status
    );

    List<DoctorSession> findByDoctor_IdAndSessionDate(
            UUID doctorId,
            LocalDate sessionDate
    );

    @Query(
        value = "SELECT pg_advisory_xact_lock(hashtextextended(:lockKey, 0))",
        nativeQuery = true
    )
    Object acquirePatientQueueLock(@Param("lockKey") String lockKey);

    List<DoctorSession> findByDoctor_Id(UUID doctorId);

    List<DoctorSession> findByRoom_IdAndSessionDate(UUID roomId, LocalDate date);

    List<DoctorSession>
            findByDoctor_IdAndSessionDateGreaterThanEqualOrderBySessionDateAscStartTimeAsc(
                    UUID doctorId,
                    LocalDate from
            );

    List<DoctorSession> findBySessionDateAndStatus(
            LocalDate date,
            SessionStatus status
    );

    List<DoctorSession> findByDoctorIdAndStatus(
            UUID doctorId,
            SessionStatus status
    );

    // Doctor portal: all sessions belonging to the authenticated doctor.
    List<DoctorSession>
            findByDoctor_User_IdOrderBySessionDateDescStartTimeDesc(
                    UUID userId
            );

    List<DoctorSession>
            findByDoctor_User_IdAndSessionDateOrderByStartTimeAsc(
                    UUID userId,
                    LocalDate sessionDate
            );

    Optional<DoctorSession> findByIdAndDoctor_User_Id(
            UUID sessionId,
            UUID userId
    );

    // Publicly discoverable sessions must be open, in the future, use a
    // supported patient duration and capacity, and belong to an available,
    // eligible doctor.
    @Query("""
            SELECT s
            FROM DoctorSession s
            JOIN FETCH s.doctor d
            JOIN FETCH d.specialisation sp
            JOIN FETCH d.user u
            LEFT JOIN FETCH s.room r
            WHERE s.status = :status
              AND (
                    :sessionDate IS NOT NULL
                    OR s.sessionDate >= :today
              )
              AND (
                    :sessionDate IS NULL
                    OR CAST(s.sessionDate AS string) = :sessionDate
              )
              AND (
                    :fromDate IS NULL
                    OR CAST(s.sessionDate AS string) >= :fromDate
              )
              AND (
                    :toDate IS NULL
                    OR CAST(s.sessionDate AS string) <= :toDate
              )
              AND (
                    s.sessionDate > :today
                    OR (
                        s.sessionDate = :today
                        AND (
                            (
                                s.consultationType = :physicalType
                                AND s.startTime > :physicalBookingCutoff
                            )
                            OR (
                                (s.consultationType IS NULL
                                    OR s.consultationType <> :physicalType)
                                AND s.startTime > :onlineBookingCutoff
                            )
                        )
                    )
              )
              AND (SELECT COUNT(a) FROM Appointment a
                   WHERE a.session.id = s.id
                     AND a.status IN :activeStatuses)
                  < s.maxAppointments
              AND s.minutesPerPatient BETWEEN 5 AND 30
              AND s.maxAppointments BETWEEN 1 AND 60
              AND d.available = true
              AND sp.active = true
              AND u.accountStatus = 'ACTIVE'
              AND u.emailVerified = true
              AND (:doctorId IS NULL OR d.id = :doctorId)
              AND (:specialisationId IS NULL OR sp.id = :specialisationId)
              AND (
                    :q IS NULL
                    OR LOWER(CONCAT(d.firstName, ' ', d.lastName))
                        LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
              )
              AND (
                    :consultationType IS NULL
                    OR s.consultationType = :consultationType
              )
            ORDER BY s.sessionDate ASC, s.startTime ASC, LOWER(d.firstName) ASC, LOWER(d.lastName) ASC, s.id ASC
            """)
    List<DoctorSession> findPublicOpenSessions(
            @Param("status") SessionStatus status,
            @Param("today") LocalDate today,
            @Param("physicalType") ConsultationType physicalType,
            @Param("physicalBookingCutoff") LocalTime physicalBookingCutoff,
            @Param("onlineBookingCutoff") LocalTime onlineBookingCutoff,
            @Param("doctorId") UUID doctorId,
            @Param("specialisationId") UUID specialisationId,
            @Param("sessionDate") String sessionDate,
            @Param("fromDate") String fromDate,
            @Param("toDate") String toDate,
            @Param("q") String q,
            @Param("consultationType") ConsultationType consultationType,
            @Param("activeStatuses") Collection<AppointmentStatus> activeStatuses
    );

    @Query(
        value = """
            SELECT s
            FROM DoctorSession s
            JOIN FETCH s.doctor d
            JOIN FETCH d.specialisation sp
            JOIN FETCH d.user u
            LEFT JOIN FETCH s.room r
            WHERE s.status = :status
              AND (
                    :sessionDate IS NOT NULL
                    OR s.sessionDate >= :today
              )
              AND (
                    :sessionDate IS NULL
                    OR CAST(s.sessionDate AS string) = :sessionDate
              )
              AND (
                    :fromDate IS NULL
                    OR CAST(s.sessionDate AS string) >= :fromDate
              )
              AND (
                    :toDate IS NULL
                    OR CAST(s.sessionDate AS string) <= :toDate
              )
              AND (
                    s.sessionDate > :today
                    OR (
                        s.sessionDate = :today
                        AND (
                            (
                                s.consultationType = :physicalType
                                AND s.startTime > :physicalBookingCutoff
                            )
                            OR (
                                (s.consultationType IS NULL
                                    OR s.consultationType <> :physicalType)
                                AND s.startTime > :onlineBookingCutoff
                            )
                        )
                    )
              )
              AND (SELECT COUNT(a) FROM Appointment a
                   WHERE a.session.id = s.id
                     AND a.status IN :activeStatuses)
                  < s.maxAppointments
              AND s.minutesPerPatient BETWEEN 5 AND 30
              AND s.maxAppointments BETWEEN 1 AND 60
              AND d.available = true
              AND sp.active = true
              AND u.accountStatus = 'ACTIVE'
              AND u.emailVerified = true
              AND (:doctorId IS NULL OR d.id = :doctorId)
              AND (:specialisationId IS NULL OR sp.id = :specialisationId)
              AND (
                    :q IS NULL
                    OR LOWER(CONCAT(d.firstName, ' ', d.lastName))
                        LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
              )
              AND (
                    :consultationType IS NULL
                    OR s.consultationType = :consultationType
              )
              AND s.endTime > :periodStart
              AND s.startTime < :periodEnd
            ORDER BY s.sessionDate ASC, s.startTime ASC, LOWER(d.firstName) ASC, LOWER(d.lastName) ASC, s.id ASC
            """,
        countQuery = """
            SELECT COUNT(s)
            FROM DoctorSession s
            JOIN s.doctor d
            JOIN d.specialisation sp
            JOIN d.user u
            WHERE s.status = :status
              AND (
                    :sessionDate IS NOT NULL
                    OR s.sessionDate >= :today
              )
              AND (
                    :sessionDate IS NULL
                    OR CAST(s.sessionDate AS string) = :sessionDate
              )
              AND (
                    :fromDate IS NULL
                    OR CAST(s.sessionDate AS string) >= :fromDate
              )
              AND (
                    :toDate IS NULL
                    OR CAST(s.sessionDate AS string) <= :toDate
              )
              AND (
                    s.sessionDate > :today
                    OR (
                        s.sessionDate = :today
                        AND (
                            (
                                s.consultationType = :physicalType
                                AND s.startTime > :physicalBookingCutoff
                            )
                            OR (
                                (s.consultationType IS NULL
                                    OR s.consultationType <> :physicalType)
                                AND s.startTime > :onlineBookingCutoff
                            )
                        )
                    )
              )
              AND (SELECT COUNT(a) FROM Appointment a
                   WHERE a.session.id = s.id
                     AND a.status IN :activeStatuses)
                  < s.maxAppointments
              AND s.minutesPerPatient BETWEEN 5 AND 30
              AND s.maxAppointments BETWEEN 1 AND 60
              AND d.available = true
              AND sp.active = true
              AND u.accountStatus = 'ACTIVE'
              AND u.emailVerified = true
              AND (:doctorId IS NULL OR d.id = :doctorId)
              AND (:specialisationId IS NULL OR sp.id = :specialisationId)
              AND (
                    :q IS NULL
                    OR LOWER(CONCAT(d.firstName, ' ', d.lastName))
                        LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
              )
              AND (
                    :consultationType IS NULL
                    OR s.consultationType = :consultationType
              )
              AND s.endTime > :periodStart
              AND s.startTime < :periodEnd
            """
    )
    Page<DoctorSession> findPublicOpenSessionsPage(
            @Param("status") SessionStatus status,
            @Param("today") LocalDate today,
            @Param("physicalType") ConsultationType physicalType,
            @Param("physicalBookingCutoff") LocalTime physicalBookingCutoff,
            @Param("onlineBookingCutoff") LocalTime onlineBookingCutoff,
            @Param("doctorId") UUID doctorId,
            @Param("specialisationId") UUID specialisationId,
            @Param("sessionDate") String sessionDate,
            @Param("fromDate") String fromDate,
            @Param("toDate") String toDate,
            @Param("q") String q,
            @Param("consultationType") ConsultationType consultationType,
            @Param("periodStart") LocalTime periodStart,
            @Param("periodEnd") LocalTime periodEnd,
            @Param("activeStatuses") Collection<AppointmentStatus> activeStatuses,
            Pageable pageable
    );

    /**
     * One batched read for the guest directory: every session for the
     * supplied doctors from the requested date onwards. Loading the doctor
     * and room in the same query avoids a per-doctor N+1.
     */
    @Query("""
            SELECT s
            FROM DoctorSession s
            JOIN FETCH s.doctor d
            LEFT JOIN FETCH s.room r
            WHERE d.id IN :doctorIds
              AND s.sessionDate >= :fromDate
            ORDER BY s.sessionDate ASC, s.startTime ASC
            """)
    List<DoctorSession> findDirectorySessions(
            @Param("doctorIds") Collection<UUID> doctorIds,
            @Param("fromDate") LocalDate fromDate
    );

    /**
     * Daily 60-patient rule: count every non-cancelled place a doctor has
     * published on the requested date. The session being edited is excluded
     * by the caller so its old value is not counted twice.
     */
    @Query("""
            SELECT COALESCE(SUM(s.maxAppointments), 0)
            FROM DoctorSession s
            WHERE s.doctor.id = :doctorId
              AND s.sessionDate = :sessionDate
              AND s.status <> :cancelledStatus
              AND (:excludedSessionId IS NULL OR s.id <> :excludedSessionId)
            """)
    long sumActiveMaxAppointmentsByDoctorAndDate(
            @Param("doctorId") UUID doctorId,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("cancelledStatus") SessionStatus cancelledStatus,
            @Param("excludedSessionId") UUID excludedSessionId
    );

    /**
     * Manager/admin session list. Unlike the public discovery feed, this
     * includes all statuses (OPEN, SCHEDULED, IN_PROGRESS, COMPLETED,
     * CANCELLED) and includes sessions that have already started or passed
     * the public booking cutoff, so the dashboard can show today's reality.
     * The caller supplies concrete date bounds, including safe sentinels for
     * omitted filters: Postgres cannot infer the type of a bare bind parameter
     * that appears only in an IS NULL predicate.
     */
    @Query(
        value = """
            SELECT s
            FROM DoctorSession s
            JOIN FETCH s.doctor d
            JOIN FETCH d.specialisation sp
            JOIN FETCH d.user u
            LEFT JOIN FETCH s.room r
            WHERE s.sessionDate >= :fromDate
              AND s.sessionDate <= :toDate
              AND s.status IN :statuses
            ORDER BY s.sessionDate ASC, s.startTime ASC, LOWER(d.firstName) ASC, LOWER(d.lastName) ASC, s.id ASC
            """,
        countQuery = """
            SELECT COUNT(s)
            FROM DoctorSession s
            WHERE s.sessionDate >= :fromDate
              AND s.sessionDate <= :toDate
              AND s.status IN :statuses
            """
    )
    Page<DoctorSession> findManagerSessionsPage(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("statuses") Collection<SessionStatus> statuses,
            Pageable pageable
    );

    @Query(value = """
            SELECT COUNT(s) > 0
            FROM doctor_sessions s
            WHERE s.doctor_id = :doctorId
              AND s.status <> :excludedStatus
              AND s.id <> :excludedSessionId
              AND s.session_date BETWEEN :sessionDate - 1
                  AND :sessionDate + 1
              AND s.session_date + s.start_time
                    < (:sessionDate + :endTime
                        + CASE
                            WHEN :endTime <= :startTime THEN INTERVAL '1 day'
                            ELSE INTERVAL '0 day'
                          END)
              AND s.session_date + s.end_time
                    + CASE
                        WHEN s.end_time <= s.start_time
                            THEN INTERVAL '1 day'
                        ELSE INTERVAL '0 day'
                      END > (:sessionDate + :startTime)
            """, nativeQuery = true)
    boolean existsOverlappingDoctorSession(
            @Param("doctorId") UUID doctorId,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludedStatus") SessionStatus excludedStatus,
            @Param("excludedSessionId") UUID excludedSessionId
    );

    @Query(value = """
            SELECT COUNT(s) > 0
            FROM doctor_sessions s
            WHERE s.room_id = :roomId
              AND s.status <> :excludedStatus
              AND s.id <> :excludedSessionId
              AND s.session_date BETWEEN :sessionDate - 1
                  AND :sessionDate + 1
              AND s.session_date + s.start_time
                    < (:sessionDate + :endTime
                        + CASE
                            WHEN :endTime <= :startTime THEN INTERVAL '1 day'
                            ELSE INTERVAL '0 day'
                          END)
              AND s.session_date + s.end_time
                    + CASE
                        WHEN s.end_time <= s.start_time
                            THEN INTERVAL '1 day'
                        ELSE INTERVAL '0 day'
                      END > (:sessionDate + :startTime)
            """, nativeQuery = true)
    boolean existsOverlappingRoomSession(
            @Param("roomId") UUID roomId,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludedStatus") SessionStatus excludedStatus,
            @Param("excludedSessionId") UUID excludedSessionId
    );

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM doctor_sessions session
                WHERE session.doctor_id = :doctorId
                  AND session.status <> :cancelledStatus
                  AND session.session_date BETWEEN CAST(:startAt AS date) - 1
                      AND CAST(:endAt AS date)
                  AND session.session_date + session.start_time < :endAt
                  AND session.session_date + session.end_time
                        + CASE
                            WHEN session.end_time <= session.start_time
                                THEN INTERVAL '1 day'
                            ELSE INTERVAL '0 day'
                          END > :startAt
            )
            """, nativeQuery = true)
    boolean existsOverlappingSession(
            @Param("doctorId") UUID doctorId,
            @Param("startAt") java.time.LocalDateTime startAt,
            @Param("endAt") java.time.LocalDateTime endAt,
            @Param("cancelledStatus") String cancelledStatus
    );
}
