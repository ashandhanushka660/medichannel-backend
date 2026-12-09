package com.medichannel.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medichannel.dto.refund.RefundRequestResponse;
import com.medichannel.entity.Appointment;
import com.medichannel.entity.RefundRequest;
import com.medichannel.entity.User;
import com.medichannel.enums.PaymentTransactionStatus;
import com.medichannel.enums.RefundRequestStatus;
import com.medichannel.exception.ConflictException;
import com.medichannel.exception.ResourceNotFoundException;
import com.medichannel.repository.PaymentRepository;
import com.medichannel.repository.RefundRequestRepository;
import com.medichannel.repository.UserRepository;
import com.medichannel.security.PatientDataProtectionService;

@Service
public class RefundService {

    public record FinancialSummary(
            BigDecimal amountPaid,
            BigDecimal amountDue,
            BigDecimal refundAmount,
            RefundRequestStatus refundStatus
    ) {
    }

    private final RefundRequestRepository refundRequestRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final PatientDataProtectionService dataProtectionService;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public RefundService(
            RefundRequestRepository refundRequestRepository,
            PaymentRepository paymentRepository,
            UserRepository userRepository,
            PatientDataProtectionService dataProtectionService,
            AuditLogService auditLogService,
            Clock clock
    ) {
        this.refundRequestRepository = refundRequestRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.dataProtectionService = dataProtectionService;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public BigDecimal netPaid(UUID appointmentId) {
        BigDecimal captured = paymentRepository.sumCompletedAmountByAppointmentId(
                appointmentId,
                PaymentTransactionStatus.COMPLETED
        );
        BigDecimal refunded = refundRequestRepository.sumAmountByAppointmentAndStatus(
                appointmentId,
                RefundRequestStatus.COMPLETED
        );
        return captured.subtract(refunded).max(BigDecimal.ZERO);
    }

    public BigDecimal amountDue(Appointment appointment) {
        return appointment.getSession().getFeeLkr()
                .subtract(netPaid(appointment.getId()))
                .max(BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public FinancialSummary financialSummary(Appointment appointment) {
        BigDecimal paid = netPaid(appointment.getId());
        RefundRequest latestRefund = refundRequestRepository
                .findFirstByAppointment_IdOrderByRequestedAtDesc(
                        appointment.getId()
                )
                .orElse(null);
        return new FinancialSummary(
                paid,
                appointment.getSession().getFeeLkr()
                        .subtract(paid)
                        .max(BigDecimal.ZERO),
                latestRefund == null ? BigDecimal.ZERO : latestRefund.getAmount(),
                latestRefund == null ? null : latestRefund.getStatus()
        );
    }

    public boolean hasPendingRefund(UUID appointmentId) {
        return refundRequestRepository.findFirstByAppointment_IdAndStatus(
                appointmentId,
                RefundRequestStatus.PENDING
        ).isPresent();
    }

    public void requestRefund(Appointment appointment, BigDecimal amount, String reason) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }

        RefundRequest pending = refundRequestRepository
                .findFirstByAppointment_IdAndStatus(
                        appointment.getId(),
                        RefundRequestStatus.PENDING
                )
                .orElse(null);
        if (pending != null) {
            pending.updateAmount(amount, reason);
            refundRequestRepository.save(pending);
            return;
        }

        refundRequestRepository.save(
                new RefundRequest(appointment, amount, reason)
        );
    }

    @Transactional(readOnly = true)
    public List<RefundRequestResponse> getPendingRefunds() {
        return refundRequestRepository
                .findAllByStatusOrderByRequestedAtAsc(
                        RefundRequestStatus.PENDING
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public RefundRequestResponse completeRefund(UUID staffUserId, UUID refundId) {
        RefundRequest refund = refundRequestRepository.findByIdForUpdate(refundId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Refund request was not found."
                ));
        if (refund.getStatus() != RefundRequestStatus.PENDING) {
            throw new ConflictException(
                    "This refund request has already been processed."
            );
        }

        User actor = userRepository.findById(staffUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Staff account was not found."
                ));
        refund.markCompleted(actor, clock.instant());
        RefundRequest saved = refundRequestRepository.saveAndFlush(refund);
        auditLogService.log(
                staffUserId,
                actor.getRole().getName(),
                "REFUND_COMPLETED",
                "Manual refund marked complete (refundId=" + refundId
                        + ", amount=" + refund.getAmount().toPlainString() + ")",
                null,
                refund.getAppointment().getId()
        );
        return toResponse(saved);
    }

    private RefundRequestResponse toResponse(RefundRequest refund) {
        Appointment appointment = refund.getAppointment();
        String patientName;
        try {
            patientName = dataProtectionService.decrypt(
                    appointment.getPatient().getFirstNameEncrypted()
            ) + " " + dataProtectionService.decrypt(
                    appointment.getPatient().getLastNameEncrypted()
            );
        } catch (IllegalArgumentException | IllegalStateException exception) {
            patientName = "Patient #" + appointment.getAppointmentNumber();
        }
        if (patientName.isBlank()) {
            patientName = "Patient #" + appointment.getAppointmentNumber();
        }
        return new RefundRequestResponse(
                refund.getId(),
                appointment.getId(),
                appointment.getBookingReference(),
                appointment.getAppointmentNumber(),
                patientName,
                appointment.getSession().getDoctor().getFirstName()
                        + " " + appointment.getSession().getDoctor().getLastName(),
                appointment.getSession().getSessionDate(),
                appointment.getSession().getStartTime(),
                refund.getAmount(),
                refund.getStatus(),
                refund.getReason(),
                refund.getRequestedAt(),
                refund.getProcessedAt()
        );
    }
}
