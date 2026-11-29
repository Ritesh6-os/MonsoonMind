package com.monsoonmind.web;

import java.time.Instant;

import com.monsoonmind.domain.IncidentStatus;
import com.monsoonmind.domain.IncidentType;

/** One report as the browser sees it. Private fields are null for the public map. */
public record IncidentResponse(
        Long id,
        Long locationId,
        IncidentType type,
        Integer depthCm,
        String description,
        String photoFile,
        double lat,
        double lng,
        IncidentStatus status,
        Long duplicateOf,
        Instant reportedAt,
        long ageMinutes,
        Instant verifiedAt,
        Long reporterId,
        Long verifiedBy,
        Boolean imageQualityOk,
        Double waterLikelihood,
        String imageHint) {}