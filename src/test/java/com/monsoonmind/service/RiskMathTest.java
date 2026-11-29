package com.monsoonmind.service;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

import com.monsoonmind.domain.RiskLevel;

class RiskMathTest {

    private static Map<String, Double> weights() {
        return new LinkedHashMap<>(RiskMath.DEFAULT_WEIGHTS);
    }

    private static Map<String, Double> inputs(Double p, Double h, Double b, Double d, Double i) {
        Map<String, Double> m = new HashMap<>();
        m.put("P", p); m.put("H", h); m.put("B", b); m.put("D", d); m.put("I", i);
        return m;
    }

    @Test
    void allInputsUseTheFormula() {
        // 0.30*80 + 0.25*90 + 0.20*70 + 0.15*60 + 0.10*85 = 24 + 22.5 + 14 + 9 + 8.5 = 78
        RiskMath.Result r = RiskMath.compute(inputs(80.0, 90.0, 70.0, 60.0, 85.0), new HashMap<>(), weights());
        assertEquals(78.0, r.score(), 0.001);
        assertEquals(RiskLevel.CRITICAL, r.level());
        assertTrue(r.flags().isEmpty());
    }

    @Test
    void missingInputIsFlaggedExcludedAndWeightsAreRenormalised() {
        Map<String, String> why = new HashMap<>();
        why.put("B", "no verified blockage report");
        RiskMath.Result r = RiskMath.compute(inputs(80.0, 60.0, null, 75.0, 70.0), why, weights());
        // (24 + 15 + 11.25 + 7) / 0.8 = 71.5625
        assertEquals(71.6, r.score(), 0.001);
        assertEquals(RiskLevel.HIGH, r.level());
        assertEquals(1, r.flags().size());
        assertTrue(r.flags().get(0).contains("Blockage evidence (B)"));
        assertTrue(r.flags().get(0).contains("no verified blockage report"));
        assertNull(r.contributions().get("B"));
    }

    @Test
    void aMissingInputIsNotTreatedAsZero() {
        RiskMath.Result missing = RiskMath.compute(inputs(80.0, 60.0, null, 75.0, 70.0), new HashMap<>(), weights());
        RiskMath.Result zero = RiskMath.compute(inputs(80.0, 60.0, 0.0, 75.0, 70.0), new HashMap<>(), weights());
        assertNotEquals(missing.score(), zero.score());
    }

    @Test
    void everyInputMissingGivesUnknown() {
        RiskMath.Result r = RiskMath.compute(inputs(null, null, null, null, null), new HashMap<>(), weights());
        assertNull(r.score());
        assertEquals(RiskLevel.UNKNOWN, r.level());
        assertEquals(5, r.flags().size());
    }

    @Test
    void levelThresholds() {
        assertEquals(RiskLevel.LOW, RiskLevel.fromScore(29.9));
        assertEquals(RiskLevel.MODERATE, RiskLevel.fromScore(30.0));
        assertEquals(RiskLevel.MODERATE, RiskLevel.fromScore(54.9));
        assertEquals(RiskLevel.HIGH, RiskLevel.fromScore(55.0));
        assertEquals(RiskLevel.HIGH, RiskLevel.fromScore(74.9));
        assertEquals(RiskLevel.CRITICAL, RiskLevel.fromScore(75.0));
        assertEquals(RiskLevel.UNKNOWN, RiskLevel.fromScore(null));
    }

    @Test
    void rainNormaliser() {
        assertEquals(0.0, RiskMath.normaliseRain(0), 0.001);
        assertEquals(50.0, RiskMath.normaliseRain(25), 0.001);
        assertEquals(100.0, RiskMath.normaliseRain(120), 0.001);   // capped at 100
    }

    @Test
    void historyAndBlockageNormalisers() {
        assertEquals(0.0, RiskMath.normaliseHistory(0), 0.001);
        assertEquals(80.0, RiskMath.normaliseHistory(4), 0.001);
        assertEquals(100.0, RiskMath.normaliseHistory(9), 0.001);
        assertEquals(33.3, RiskMath.normaliseBlockage(1), 0.05);
        assertEquals(100.0, RiskMath.normaliseBlockage(3), 0.001);
    }

    @Test
    void drainageNeverInspectedIsTheWorstCase() {
        assertEquals(100.0, RiskMath.normaliseDrainage(null, 30), 0.001);
    }

    @Test
    void drainageIsZeroUntilOverdueThenGrows() {
        assertEquals(0.0, RiskMath.normaliseDrainage(10L, 30), 0.001);
        assertEquals(0.0, RiskMath.normaliseDrainage(30L, 30), 0.001);
        assertEquals(25.0, RiskMath.normaliseDrainage(45L, 30), 0.001);    // 15 days overdue
        assertEquals(100.0, RiskMath.normaliseDrainage(200L, 30), 0.001);  // capped
    }
}