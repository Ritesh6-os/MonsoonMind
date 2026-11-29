package com.monsoonmind.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.monsoonmind.domain.RiskLevel;

/**
 * The risk formula, with no database and no Spring, so it is easy to test.
 *
 *   R = 0.30*P + 0.25*H + 0.20*B + 0.15*D + 0.10*I      (each input is 0-100)
 *
 * If an input is missing (null) it is FLAGGED and EXCLUDED, and the remaining weights are scaled up
 * so they still add to 1. A missing input is never treated as zero.
 *
 * How each input is turned into 0-100 (these are tunable assumptions, not official standards):
 *   P  rainfall severity    = latest mm/hr / 50 * 100          (50 mm/hr or more = 100)
 *   H  historical flooding  = verified reports in 90 days / 5 * 100
 *   B  blockage evidence    = verified blockages in 14 days / 3 * 100
 *   D  drainage maintenance = days overdue for inspection / 60 * 100 (never inspected = 100)
 *   I  critical access      = the location's impact score, as stored
 */
public final class RiskMath {

    private RiskMath() {}

    public static final List<String> FACTORS = List.of("P", "H", "B", "D", "I");

    public static final Map<String, String> NAMES = Map.of(
            "P", "Rainfall severity",
            "H", "Historical flooding",
            "B", "Blockage evidence",
            "D", "Drainage maintenance",
            "I", "Critical-access impact");

    public static final Map<String, Double> DEFAULT_WEIGHTS = Map.of(
            "P", 0.30, "H", 0.25, "B", 0.20, "D", 0.15, "I", 0.10);

    public static final double HEAVY_RAIN_MM_PER_HR = 50.0;
    public static final double FULL_HISTORY_COUNT = 5.0;
    public static final double FULL_BLOCKAGE_COUNT = 3.0;
    public static final double FULL_OVERDUE_DAYS = 60.0;

    public record Result(Double score, RiskLevel level, Map<String, Double> contributions, List<String> flags) {}

    public static double normaliseRain(double mmPerHr) {
        return clamp(mmPerHr / HEAVY_RAIN_MM_PER_HR * 100.0);
    }

    public static double normaliseHistory(long verifiedIncidentsIn90Days) {
        return clamp(verifiedIncidentsIn90Days / FULL_HISTORY_COUNT * 100.0);
    }

    public static double normaliseBlockage(long verifiedBlockagesIn14Days) {
        return clamp(verifiedBlockagesIn14Days / FULL_BLOCKAGE_COUNT * 100.0);
    }

    /** daysSinceInspection == null means never inspected, which is the worst case. */
    public static double normaliseDrainage(Long daysSinceInspection, int intervalDays) {
        if (daysSinceInspection == null) return 100.0;
        long overdue = daysSinceInspection - intervalDays;
        return overdue <= 0 ? 0.0 : clamp(overdue / FULL_OVERDUE_DAYS * 100.0);
    }

    /**
     * @param inputs         factor letter -> value 0-100, or null when the input is missing
     * @param missingReasons factor letter -> why it is missing (used in the flag text)
     * @param weights        factor letter -> weight
     */
    public static Result compute(Map<String, Double> inputs, Map<String, String> missingReasons,
                                 Map<String, Double> weights) {
        Map<String, Double> contributions = new LinkedHashMap<>();
        List<String> flags = new ArrayList<>();
        double sumWeights = 0;

        for (String k : FACTORS) {
            if (inputs.get(k) == null) {
                String why = missingReasons.getOrDefault(k, "no data");
                flags.add(NAMES.get(k) + " (" + k + ") missing: " + why
                        + ". Excluded; remaining weights re-normalised.");
                contributions.put(k, null);
            } else {
                sumWeights += weights.get(k);
            }
        }
        if (sumWeights <= 0) {
            return new Result(null, RiskLevel.UNKNOWN, contributions, flags);
        }

        double score = 0;
        for (String k : FACTORS) {
            Double v = inputs.get(k);
            if (v != null) {
                double c = weights.get(k) / sumWeights * v;
                contributions.put(k, round1(c));
                score += c;
            }
        }
        double rounded = round1(score);
        return new Result(rounded, RiskLevel.fromScore(rounded), contributions, flags);
    }

    public static double clamp(double v) {
        return Math.max(0.0, Math.min(100.0, v));
    }

    public static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}