package com.medichannel.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.medichannel.entity.DoctorAvailabilityBlock;

public interface DoctorAvailabilityBlockRepository
        extends JpaRepository<DoctorAvailabilityBlock, UUID> {

    @Query("""
            SELECT COUNT(block) > 0
            FROM DoctorAvailabilityBlock block
            WHERE block.doctor.id = :doctorId
              AND block.active = true
              AND block.startAt < :endAt
              AND block.endAt > :startAt
            """)
    boolean existsActiveOverlap(
            @Param("doctorId") UUID doctorId,
            @Param("startAt") LocalDateTime startAt,
            @Param("endAt") LocalDateTime endAt
    );

    @Query("""
            SELECT block
            FROM DoctorAvailabilityBlock block
            JOIN FETCH block.doctor doctor
            JOIN FETCH doctor.specialisation specialisation
            WHERE block.active = true
              AND block.endAt > :now
            ORDER BY block.startAt ASC, doctor.firstName ASC, doctor.lastName ASC
            """)
    List<DoctorAvailabilityBlock> findActiveBlocksAfter(
            @Param("now") LocalDateTime now
    );

    @Query("""
            SELECT block
            FROM DoctorAvailabilityBlock block
            JOIN FETCH block.doctor doctor
            WHERE block.id = :blockId
              AND doctor.id = :doctorId
            """)
    Optional<DoctorAvailabilityBlock> findByIdAndDoctorId(
            @Param("blockId") UUID blockId,
            @Param("doctorId") UUID doctorId
    );
}
