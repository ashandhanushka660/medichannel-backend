package com.medichannel.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.medichannel.enums.PaymentTransactionStatus;
import com.medichannel.enums.RefundRequestStatus;
import com.medichannel.repository.PaymentRepository;
import com.medichannel.repository.RefundRequestRepository;
import com.medichannel.repository.UserRepository;
import com.medichannel.security.PatientDataProtectionService;

class RefundServiceUnitTests {

    @Test
    void netPaidSubtractsCompletedRefundsFromCapturedPayments() {
        PaymentRepository payments = mock(PaymentRepository.class);
        RefundRequestRepository refunds = mock(RefundRequestRepository.class);
        UUID appointmentId = UUID.randomUUID();
        when(payments.sumCompletedAmountByAppointmentId(
                eq(appointmentId),
                eq(PaymentTransactionStatus.COMPLETED)
        )).thenReturn(new BigDecimal("8500.00"));
        when(refunds.sumAmountByAppointmentAndStatus(
                eq(appointmentId),
                eq(RefundRequestStatus.COMPLETED)
        )).thenReturn(new BigDecimal("1200.00"));

        RefundService service = new RefundService(
                refunds,
                payments,
                mock(UserRepository.class),
                mock(PatientDataProtectionService.class),
                mock(AuditLogService.class),
                Clock.fixed(Instant.parse("2026-04-04T10:00:00Z"), ZoneOffset.UTC)
        );

        assertEquals(
                new BigDecimal("7300.00"),
                service.netPaid(appointmentId)
        );
    }
}
