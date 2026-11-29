package com.monsoonmind.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.monsoonmind.domain.RiskAssessment;

public interface RiskAssessmentRepository extends JpaRepository<RiskAssessment, Long> {
    Optional<RiskAssessment> findFirstByLocationIdOrderByComputedAtDesc(Long locationId);
}