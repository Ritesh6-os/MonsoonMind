package com.monsoonmind.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.monsoonmind.domain.ConfigEntry;
import com.monsoonmind.repository.ConfigRepository;

/** Writes the default settings into the config table, so they are visible and editable later. Never overwrites. */
@Component
public class ConfigSeeder implements CommandLineRunner {

    private final ConfigRepository repo;

    public ConfigSeeder(ConfigRepository repo) {
        this.repo = repo;
    }

    @Override
    public void run(String... args) {
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put("weight.P", "0.30");
        defaults.put("weight.H", "0.25");
        defaults.put("weight.B", "0.20");
        defaults.put("weight.D", "0.15");
        defaults.put("weight.I", "0.10");
        defaults.put("workorder.threshold", "75");
        defaults.put("priority.w_urgency", "0.60");
        defaults.put("priority.w_impact", "0.25");
        defaults.put("priority.w_history", "0.15");
        defaults.put("duplicate.window-minutes", "30");
        defaults.put("duplicate.radius-m", "150");
        defaults.forEach((k, v) -> {
            if (!repo.existsById(k)) repo.save(new ConfigEntry(k, v));
        });
    }
}