package com.monsoonmind.ai;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One AI assessment per incident. Stored in its own table so the incidents table does not change. */
@Entity
@Table(name = "incident_ai_assessments")
public class IncidentAiAssessment {

    @Id
    Long incidentId;

    @Column(length = 16)
    String source;                 // GEMINI_PHOTO or CITIZEN_ONLY

    @Column(length = 60)
    String model;

    Integer depthMinCm;
    Integer depthMaxCm;

    @Column(length = 8)
    String depthConfidence;        // low | medium | high

    @Column(length = 60)
    String referenceObject;

    Integer depthUsedCm;           // the depth that went into the score (null if unknown)

    Boolean drainBlocked;
    Boolean debrisVisible;

    @Column(length = 16)
    String roadPassable;           // passable | difficult | impassable | unknown

    Integer severity;              // 0-100, null when there is not enough evidence

    @Column(length = 16)
    String severityLevel;          // LOW | MODERATE | HIGH | CRITICAL | UNKNOWN

    @Column(length = 300)
    String summary;

    @Column(columnDefinition = "TEXT")
    String flags;                  // one data-quality note per line

    boolean reportFromAi;

    @Column(columnDefinition = "TEXT")
    String reportJson;

    Instant createdAt;

    protected IncidentAiAssessment() {
        // for JPA
    }

    IncidentAiAssessment(Long incidentId) {
        this.incidentId = incidentId;
    }
}