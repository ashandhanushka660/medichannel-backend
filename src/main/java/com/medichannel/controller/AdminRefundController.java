package com.medichannel.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.medichannel.dto.refund.RefundRequestResponse;
import com.medichannel.service.RefundService;

@RestController
@RequestMapping("/api/v1/admin/refunds")
public class AdminRefundController {

    private final RefundService refundService;

    public AdminRefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    @GetMapping
    public ResponseEntity<List<RefundRequestResponse>> getPendingRefunds() {
        return ResponseEntity.ok(refundService.getPendingRefunds());
    }

    @PatchMapping("/{refundId}/complete")
    public ResponseEntity<RefundRequestResponse> completeRefund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID refundId
    ) {
        return ResponseEntity.ok(
                refundService.completeRefund(
                        UUID.fromString(jwt.getSubject()),
                        refundId
                )
        );
    }
}
