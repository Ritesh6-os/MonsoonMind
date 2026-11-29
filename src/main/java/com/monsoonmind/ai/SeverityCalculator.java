package com.monsoonmind.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns observations (from the photo and the reporter) into a 0-100 "photo severity" score.
 * The AI never invents this number: it only supplies observations, and this plain formula does the maths.
 *
 *   severity = 0.50 * depth + 0.25 * road + 0.15 * drain + 0.10 * debris      (each part 0-100)
 *
 * Same rule as the main risk score: an unknown input is FLAGGED and left out (weights re-normalised),
 * never silently counted as zero. Levels use the same cut-offs as the main score.
 * This score is provisional: it is a candidate for the "blockage evidence" input B after an official verifies the report.
 */
final class SeverityCalculator {

    record Result(Integer score, String level, List<String> flags) {}

    private SeverityCalculator() {}

    static String levelOf(int score) {
        if (score < 30) return "LOW";
        if (score < 55) return "MODERATE";
        if (score < 75) return "HIGH";
        return "CRITICAL";
    }

    static Result compute(Integer depthCm, String road, Boolean drainBlocked, Boolean debris) {
        List<String> flags = new ArrayList<>();
        double sum = 0, weights = 0;

        if (depthCm != null) {
            sum += 0.50 * Math.min(100.0, depthCm * 100.0 / 60.0);   // 60 cm or more counts as 100
            weights += 0.50;
        } else {
            flags.add("Water depth unknown: left out of the photo score (weights re-normalised).");
        }

        Double roadValue = roadValue(road);
        if (roadValue != null) {
            sum += 0.25 * roadValue;
            weights += 0.25;
        } else {
            flags.add("Road passability unknown: left out of the photo score.");
        }

        if (drainBlocked != null) {
            sum += 0.15 * (drainBlocked ? 100.0 : 0.0);
            weights += 0.15;
        } else {
            flags.add("Drain condition unknown: left out of the photo score.");
        }

        if (debris != null) {
            sum += 0.10 * (debris ? 100.0 : 0.0);
            weights += 0.10;
        } else {
            flags.add("Debris unknown: left out of the photo score.");
        }

        if (weights == 0) {
            flags.add("Not enough evidence to give a severity score.");
            return new Result(null, "UNKNOWN", flags);
        }
        int score = (int) Math.round(sum / weights);
        return new Result(score, levelOf(score), flags);
    }

    private static Double roadValue(String road) {
        if ("passable".equals(road)) return 0.0;
        if ("difficult".equals(road)) return 60.0;
        if ("impassable".equals(road)) return 100.0;
        return null;
    }
}