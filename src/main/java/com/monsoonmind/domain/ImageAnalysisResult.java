package com.monsoonmind.domain;

import java.util.List;

/**
 * Advisory result of looking at a photo. It never verifies a report: a human official always does that.
 * waterLikelihood is a rough 0-1 guess and cannot measure water depth.
 */
public record ImageAnalysisResult(
        boolean qualityOk,
        List<String> qualityFlags,
        Double waterLikelihood,
        String hint) {}