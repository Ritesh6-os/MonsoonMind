package com.monsoonmind.config;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.monsoonmind.domain.Incident;
import com.monsoonmind.domain.IncidentStatus;
import com.monsoonmind.domain.IncidentType;
import com.monsoonmind.domain.Location;
import com.monsoonmind.domain.RainfallRecord;
import com.monsoonmind.domain.User;
import com.monsoonmind.repository.IncidentRepository;
import com.monsoonmind.repository.LocationRepository;
import com.monsoonmind.repository.RainfallRecordRepository;
import com.monsoonmind.repository.UserRepository;
import com.monsoonmind.service.RiskCalculationService;

/**
 * Creates simulated rainfall and past reports, all relative to "now", the first time the app starts.
 * Runs after the users and locations have been created, then calculates the first risk scores.
 *
 *   Road A = Riverside Underpass      current flooding, repeated blockages, never inspected
 *   Road B = Market Street Junction   repeated blockages over three months
 *   Road C = Central Hospital Road    flooding only long ago (outside the 90-day window)
 *   Lakeview Colony                   no blockage evidence and no recent inspection (flagged)
 *   Old Bus Depot                     rainfall reading is 7 hours old (stale, flagged)
 */
@Component
public class DemoDataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final LocationRepository locations;
    private final UserRepository users;
    private final RainfallRecordRepository rainfall;
    private final IncidentRepository incidents;
    private final RiskCalculationService risk;

    public DemoDataSeeder(LocationRepository locations, UserRepository users, RainfallRecordRepository rainfall,
                          IncidentRepository incidents, RiskCalculationService risk) {
        this.locations = locations;
        this.users = users;
        this.rainfall = rainfall;
        this.incidents = incidents;
        this.risk = risk;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (rainfall.count() == 0) {
            seed();
        }
        int n = risk.assessAll().size();
        log.info("Calculated risk scores for {} locations.", n);
    }

    private void seed() {
        Map<String, Location> byName = new HashMap<>();
        locations.findAll().forEach(l -> byName.put(l.getName(), l));
        Location a = byName.get("Riverside Underpass");
        Location b = byName.get("Market Street Junction");
        Location c = byName.get("Central Hospital Road");
        Location d = byName.get("Lakeview Colony");
        Location e = byName.get("Old Bus Depot");
        User citizen = users.findByEmailIgnoreCase("citizen@demo.city").orElse(null);
        User official = users.findByEmailIgnoreCase("official@demo.city").orElse(null);
        if (a == null || b == null || c == null || d == null || e == null || citizen == null || official == null) {
            log.warn("Demo data skipped: the demo locations or demo users are missing.");
            return;
        }

        Instant now = Instant.now();
        // Simulated rainfall in mm per hour. Old Bus Depot's reading is deliberately stale.
        rain(a, 40, now.minus(Duration.ofMinutes(10)));
        rain(b, 40, now.minus(Duration.ofMinutes(10)));
        rain(c, 40, now.minus(Duration.ofMinutes(10)));
        rain(d, 40, now.minus(Duration.ofMinutes(10)));
        rain(e, 25, now.minus(Duration.ofHours(7)));

        // Road A: waterlogging right now, plus a history of blockages and flooding
        incident(a, citizen, official, IncidentType.FLOODING, 35, "Water over the kerb, cars turning back.",
                Duration.ofMinutes(20), IncidentStatus.PENDING);
        incident(a, citizen, official, IncidentType.BLOCKAGE, 10, "Plastic and leaves blocking the culvert inlet.",
                Duration.ofMinutes(45), IncidentStatus.VERIFIED);
        incident(a, citizen, official, IncidentType.BLOCKAGE, 5, "Culvert inlet blocked again after rain.",
                Duration.ofDays(3), IncidentStatus.VERIFIED);
        incident(a, citizen, official, IncidentType.FLOODING, 30, "Underpass flooded during the evening rain.",
                Duration.ofDays(30), IncidentStatus.VERIFIED);
        incident(a, citizen, official, IncidentType.FLOODING, 25, "Water standing in the underpass.",
                Duration.ofDays(60), IncidentStatus.VERIFIED);

        // Road B: the same drain keeps getting blocked
        for (int days : new int[]{75, 50, 25, 9}) {
            incident(b, citizen, official, IncidentType.BLOCKAGE, 0, "Storm drain grating blocked with debris.",
                    Duration.ofDays(days), IncidentStatus.VERIFIED);
        }
        incident(b, citizen, official, IncidentType.STANDING_WATER, 8, "Puddle has not drained since morning.",
                Duration.ofMinutes(185), IncidentStatus.PENDING);

        // Road C: old flooding only (more than 90 days ago)
        incident(c, citizen, official, IncidentType.FLOODING, 40, "Flooded after heavy rain (old report).",
                Duration.ofDays(130), IncidentStatus.VERIFIED);
        incident(c, citizen, official, IncidentType.FLOODING, 30, "Flooded after heavy rain (old report).",
                Duration.ofDays(155), IncidentStatus.VERIFIED);

        log.info("Created simulated rainfall and report history.");
    }

    private void rain(Location loc, double mmPerHr, Instant at) {
        RainfallRecord r = new RainfallRecord();
        r.setLocation(loc);
        r.setMmPerHr(mmPerHr);
        r.setRecordedAt(at);
        rainfall.save(r);
    }

    private void incident(Location loc, User reporter, User verifier, IncidentType type, Integer depth,
                          String description, Duration age, IncidentStatus status) {
        Instant reportedAt = Instant.now().minus(age);
        Incident i = new Incident();
        i.setLocation(loc);
        i.setReporter(reporter);
        i.setType(type);
        i.setDepthCm(depth);
        i.setDescription(description);
        i.setLat(loc.getLat() + 0.0001);
        i.setLng(loc.getLng() + 0.0001);
        i.setStatus(status);
        i.setReportedAt(reportedAt);
        if (status == IncidentStatus.VERIFIED) {
            i.setVerifiedBy(verifier);
            i.setVerifiedAt(reportedAt.plus(Duration.ofMinutes(15)));
        }
        incidents.save(i);
    }
}