package com.medichannel.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.medichannel.dto.availability.DoctorAvailabilityBlockRequest;
import com.medichannel.dto.availability.DoctorAvailabilityBlockResponse;
import com.medichannel.service.DoctorAvailabilityBlockService;

@RestController
@RequestMapping("/api/v1/manager/doctor-availability-blocks")
public class ManagerDoctorAvailabilityController {

    private final DoctorAvailabilityBlockService blockService;

    public ManagerDoctorAvailabilityController(
            DoctorAvailabilityBlockService blockService
    ) {
        this.blockService = blockService;
    }

    @GetMapping
    public ResponseEntity<List<DoctorAvailabilityBlockResponse>> listBlocks() {
        return ResponseEntity.ok(blockService.listActiveBlocks());
    }

    @PostMapping
    public ResponseEntity<DoctorAvailabilityBlockResponse> createBlock(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody DoctorAvailabilityBlockRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                blockService.createBlock(
                        UUID.fromString(jwt.getSubject()),
                        request
                )
        );
    }

    @DeleteMapping("/{blockId}")
    public ResponseEntity<Void> removeBlock(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID blockId
    ) {
        blockService.removeBlock(UUID.fromString(jwt.getSubject()), blockId);
        return ResponseEntity.noContent().build();
    }
}
