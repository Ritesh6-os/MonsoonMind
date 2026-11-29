package com.monsoonmind.domain;

public enum RiskLevel {
    LOW, MODERATE, HIGH, CRITICAL, UNKNOWN;

    /** LOW <30, MODERATE <55, HIGH <75, CRITICAL >=75. A null score means we could not calculate. */
    public static RiskLevel fromScore(Double score) {
        if (score == null) return UNKNOWN;
        if (score >= 75) return CRITICAL;
        if (score >= 55) return HIGH;
        if (score >= 30) return MODERATE;
        return LOW;
    }
}