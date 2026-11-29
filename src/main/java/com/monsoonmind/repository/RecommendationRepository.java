package com.monsoonmind.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.monsoonmind.domain.Recommendation;
import com.monsoonmind.domain.RecommendationStatus;

public interface RecommendationRepository extends JpaRepository<Recommendation, Long> {
    List<Recommendation> findByStatus(RecommendationStatus status);
    boolean existsByLocationIdAndStatus(Long locationId, RecommendationStatus status);
}