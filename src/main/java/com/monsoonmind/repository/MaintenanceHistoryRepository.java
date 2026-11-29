package com.monsoonmind.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.monsoonmind.domain.MaintenanceHistory;

public interface MaintenanceHistoryRepository extends JpaRepository<MaintenanceHistory, Long> {
    List<MaintenanceHistory> findByLocationIdOrderByPerformedAtDesc(Long locationId);
}