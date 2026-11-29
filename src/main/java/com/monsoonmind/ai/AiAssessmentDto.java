package com.monsoonmind.ai;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

/** What the browser receives from POST /api/incidents/{id}/ai-assessment. */
public record AiAssessmentDto(
        long incidentId,
        String source,            // GEMINI_PHOTO or CITIZEN_ONLY
        String model,
        String createdAt,
        Integer depthMinCm,
        Integer depthMaxCm,
        String depthConfidence,
        String referenceObject,
        Integer depthUsedCm,
        Boolean drainBlocked,
        Boolean debrisVisible,
        String roadPassable,
        Integer severity,         // provisional photo severity 0-100 (null = not enough evidence)
        String severityLevel,
        String summary,
        List<String> flags,
        boolean reportFromAi,
        JsonNode report,
        String disclaimer) {
}