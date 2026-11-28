package com.medichannel.controller;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.medichannel.dto.audit.AuditLogResponse;
import com.medichannel.dto.common.PagedResponse;
import com.medichannel.service.AuditLogService;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /**
     * Read-only by design. Audit rows are append-only (enforced by V19
     * database triggers), so no update or delete endpoint is exposed.
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PagedResponse<AuditLogResponse>> getAuditLogs(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) UUID appointmentId,
            @RequestParam(required = false) String userRole,
            @RequestParam(required = false) String ipAddress,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size
    ) {
        Page<AuditLogResponse> result = auditLogService.getAuditLogs(
                action, userId, appointmentId, userRole, ipAddress,
                from, to, page, size
        );
        return ResponseEntity.ok(PagedResponse.from(result));
    }
}
