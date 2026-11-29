package com.monsoonmind.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.monsoonmind.domain.RainfallRecord;

public interface RainfallRecordRepository extends JpaRepository<RainfallRecord, Long> {
    Optional<RainfallRecord> findFirstByLocationIdOrderByRecordedAtDesc(Long locationId);
}