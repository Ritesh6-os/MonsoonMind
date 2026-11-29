package com.monsoonmind.service;

import org.springframework.stereotype.Service;

import com.monsoonmind.repository.ConfigRepository;

/** Reads tunable settings from the config table, with safe defaults if a value is missing or invalid. */
@Service
public class ConfigService {

    private final ConfigRepository repo;

    public ConfigService(ConfigRepository repo) {
        this.repo = repo;
    }

    public double getDouble(String key, double fallback) {
        return repo.findById(key).map(e -> {
            try {
                return Double.parseDouble(e.getValue());
            } catch (NumberFormatException ex) {
                return fallback;
            }
        }).orElse(fallback);
    }

    /** A work order is created when the risk score reaches this value. */
    public double workOrderThreshold() { return getDouble("workorder.threshold", 75); }

    // Work order priority = w_urgency * score + w_impact * impact + w_history * history
    public double priorityWeightUrgency() { return getDouble("priority.w_urgency", 0.60); }
    public double priorityWeightImpact() { return getDouble("priority.w_impact", 0.25); }
    public double priorityWeightHistory() { return getDouble("priority.w_history", 0.15); }
}