package com.monsoonmind.config;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.monsoonmind.domain.Location;
import com.monsoonmind.repository.LocationRepository;

/** Creates the 5 fictional "Demo City" locations on an empty database. */
@Component
public class LocationSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(LocationSeeder.class);
    private final LocationRepository locations;

    public LocationSeeder(LocationRepository locations) {
        this.locations = locations;
    }

    @Override
    public void run(String... args) {
        if (locations.count() > 0) return;
        Instant now = Instant.now();
        add("Riverside Underpass", "Ward 4", 12.9716, 77.5946, 85, null);                       // never inspected
        add("Market Street Junction", "Ward 2", 12.9780, 77.6010, 70, now.minus(45, ChronoUnit.DAYS));
        add("Central Hospital Road", "Ward 1", 12.9690, 77.5890, 100, now.minus(10, ChronoUnit.DAYS));
        add("Lakeview Colony", "Ward 6", 12.9850, 77.6100, 30, now.minus(70, ChronoUnit.DAYS));
        add("Old Bus Depot", "Ward 3", 12.9600, 77.6000, 40, now.minus(5, ChronoUnit.DAYS));
        log.info("Created 5 demo locations.");
    }

    private void add(String name, String ward, double lat, double lng, int impact, Instant lastInspection) {
        Location l = new Location();
        l.setName(name);
        l.setWard(ward);
        l.setLat(lat);
        l.setLng(lng);
        l.setImpactScore(impact);
        l.setLastInspectionAt(lastInspection);
        locations.save(l);
    }
}