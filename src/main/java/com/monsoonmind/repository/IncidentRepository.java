package com.monsoonmind.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.monsoonmind.domain.Incident;
import com.monsoonmind.domain.IncidentStatus;
import com.monsoonmind.domain.IncidentType;

public interface IncidentRepository extends JpaRepository<Incident, Long> {
    List<Incident> findByStatusOrderByReportedAtDesc(IncidentStatus status);
    List<Incident> findByLocationIdOrderByReportedAtDesc(Long locationId);
    List<Incident> findByReporterIdOrderByReportedAtDesc(Long reporterId);
    List<Incident> findByReportedAtAfterOrderByReportedAtDesc(Instant since);

    long countByLocationIdAndStatusAndTypeAndReportedAtAfter(
            Long locationId, IncidentStatus status, IncidentType type, Instant since);
    long countByLocationIdAndStatusAndReportedAtAfter(Long locationId, IncidentStatus status, Instant since);

    // Used by the risk calculation: duplicates (grouped reports) are not counted twice
    long countByLocationIdAndStatusAndDuplicateOfIsNullAndReportedAtAfter(
            Long locationId, IncidentStatus status, Instant since);
    long countByLocationIdAndStatusAndTypeAndDuplicateOfIsNullAndReportedAtAfter(
            Long locationId, IncidentStatus status, IncidentType type, Instant since);

    /** Candidates for duplicate detection: same location and type, recent, not rejected. */
    List<Incident> findByLocationIdAndTypeAndStatusNotAndDuplicateOfIsNullAndReportedAtAfter(
            Long locationId, IncidentType type, IncidentStatus excluded, Instant since);
}