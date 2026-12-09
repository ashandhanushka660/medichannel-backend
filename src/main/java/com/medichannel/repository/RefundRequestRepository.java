package com.medichannel.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.medichannel.entity.RefundRequest;
import com.medichannel.enums.RefundRequestStatus;

import jakarta.persistence.LockModeType;

@Repository
public interface RefundRequestRepository extends JpaRepository<RefundRequest, UUID> {

    List<RefundRequest> findAllByStatusOrderByRequestedAtAsc(
            RefundRequestStatus status
    );

    Optional<RefundRequest> findFirstByAppointment_IdAndStatus(
            UUID appointmentId,
            RefundRequestStatus status
    );

    Optional<RefundRequest> findFirstByAppointment_IdOrderByRequestedAtDesc(
            UUID appointmentId
    );

    @Query("""
            SELECT COALESCE(SUM(r.amount), 0)
            FROM RefundRequest r
            WHERE r.appointment.id = :appointmentId
              AND r.status = :status
            """)
    BigDecimal sumAmountByAppointmentAndStatus(
            @Param("appointmentId") UUID appointmentId,
            @Param("status") RefundRequestStatus status
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RefundRequest r WHERE r.id = :refundId")
    Optional<RefundRequest> findByIdForUpdate(
            @Param("refundId") UUID refundId
    );
}
