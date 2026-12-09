package com.medichannel.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medichannel.dto.availability.DoctorAvailabilityBlockRequest;
import com.medichannel.dto.availability.DoctorAvailabilityBlockResponse;
import com.medichannel.entity.Doctor;
import com.medichannel.entity.DoctorAvailabilityBlock;
import com.medichannel.entity.User;
import com.medichannel.enums.SessionStatus;
import com.medichannel.exception.ConflictException;
import com.medichannel.exception.ResourceNotFoundException;
import com.medichannel.repository.DoctorAvailabilityBlockRepository;
import com.medichannel.repository.DoctorRepository;
import com.medichannel.repository.DoctorSessionRepository;
import com.medichannel.repository.UserRepository;

@Service
public class DoctorAvailabilityBlockService {

    private final DoctorAvailabilityBlockRepository blockRepository;
    private final DoctorRepository doctorRepository;
    private final DoctorSessionRepository doctorSessionRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public DoctorAvailabilityBlockService(
            DoctorAvailabilityBlockRepository blockRepository,
            DoctorRepository doctorRepository,
            DoctorSessionRepository doctorSessionRepository,
            UserRepository userRepository,
            AuditLogService auditLogService,
            Clock clock
    ) {
        this.blockRepository = blockRepository;
        this.doctorRepository = doctorRepository;
        this.doctorSessionRepository = doctorSessionRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<DoctorAvailabilityBlockResponse> listActiveBlocks() {
        return blockRepository.findActiveBlocksAfter(LocalDateTime.now(clock))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public DoctorAvailabilityBlockResponse createBlock(
            UUID actorUserId,
            DoctorAvailabilityBlockRequest request
    ) {
        if (request == null
                || request.doctorId() == null
                || request.startAt() == null
                || request.endAt() == null) {
            throw new IllegalArgumentException(
                    "Doctor and unavailable start/end times are required."
            );
        }
        if (!request.endAt().isAfter(request.startAt())) {
            throw new IllegalArgumentException(
                    "Unavailable end time must be after its start time."
            );
        }
        if (!request.endAt().isAfter(LocalDateTime.now(clock))) {
            throw new IllegalArgumentException(
                    "Unavailable time must extend into the future."
            );
        }

        Doctor doctor = doctorRepository.findById(request.doctorId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Doctor profile was not found."
                ));

        if (blockRepository.existsActiveOverlap(
                doctor.getId(),
                request.startAt(),
                request.endAt()
        )) {
            throw new ConflictException(
                    "This unavailable range overlaps an existing block."
            );
        }

        if (doctorSessionRepository.existsOverlappingSession(
                doctor.getId(),
                request.startAt(),
                request.endAt(),
                SessionStatus.CANCELLED.name()
        )) {
            throw new ConflictException(
                    "A scheduled session overlaps this unavailable range. "
                            + "Cancel or reschedule the session first."
            );
        }

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Manager account was not found."
                ));
        DoctorAvailabilityBlock block = new DoctorAvailabilityBlock(
                doctor,
                request.startAt(),
                request.endAt(),
                actor
        );

        try {
            DoctorAvailabilityBlockResponse response =
                    toResponse(blockRepository.saveAndFlush(block));
            auditLogService.log(
                    actorUserId,
                    actor.getRole().getName(),
                    "DOCTOR_AVAILABILITY_BLOCKED",
                    "Doctor availability blocked (doctorId=" + doctor.getId()
                            + ", start=" + request.startAt()
                            + ", end=" + request.endAt() + ")",
                    null,
                    doctor.getId()
            );
            return response;
        } catch (DataIntegrityViolationException exception) {
            if (hasSqlState(exception, "23514")) {
                throw new ConflictException(
                        "A scheduled session overlaps this unavailable range."
                );
            }
            if (hasSqlState(exception, "23P01")) {
                throw new ConflictException(
                        "This unavailable range overlaps an existing block."
                );
            }
            throw exception;
        }
    }

    @Transactional
    public void removeBlock(UUID actorUserId, UUID blockId) {
        DoctorAvailabilityBlock block = blockRepository.findById(blockId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Unavailable time block was not found."
                ));
        if (!block.isActive()) return;

        block.deactivate();
        blockRepository.saveAndFlush(block);
        auditLogService.log(
                actorUserId,
                "MANAGER",
                "DOCTOR_AVAILABILITY_RESTORED",
                "Doctor availability restored (blockId=" + blockId
                        + ", doctorId=" + block.getDoctor().getId() + ")",
                null,
                block.getDoctor().getId()
        );
    }

    private DoctorAvailabilityBlockResponse toResponse(
            DoctorAvailabilityBlock block
    ) {
        Doctor doctor = block.getDoctor();
        return new DoctorAvailabilityBlockResponse(
                block.getId(),
                doctor.getId(),
                "Dr. " + doctor.getFirstName() + " " + doctor.getLastName(),
                doctor.getSpecialisation().getName(),
                block.getStartAt(),
                block.getEndAt(),
                block.isActive(),
                block.getCreatedAt()
        );
    }

    private boolean hasSqlState(
            Throwable throwable,
            String expectedState
    ) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof java.sql.SQLException sqlException
                    && expectedState.equals(sqlException.getSQLState())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
