package com.monsoonmind.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.monsoonmind.domain.IncidentStatus;
import com.monsoonmind.domain.IncidentType;
import com.monsoonmind.domain.Location;
import com.monsoonmind.domain.RainfallRecord;
import com.monsoonmind.domain.RiskAssessment;
import com.monsoonmind.repository.ConfigRepository;
import com.monsoonmind.repository.IncidentRepository;
import com.monsoonmind.repository.LocationRepository;
import com.monsoonmind.repository.RainfallRecordRepository;
import com.monsoonmind.repository.RiskAssessmentRepository;

/** Collects the five inputs for a location, runs RiskMath, and stores every result in risk_assessments. */
@Service
public class RiskCalculationService {

    private static final Duration HISTORY_WINDOW = Duration.ofDays(90);
    private static final Duration BLOCKAGE_WINDOW = Duration.ofDays(14);

    private final LocationRepository locations;
    private final RainfallRecordRepository rainfall;
    private final IncidentRepository incidents;
    private final RiskAssessmentRepository assessments;
    private final ConfigRepository config;
    private final ApplicationEventPublisher events;
    private final long rainStaleHours;

    public RiskCalculationService(LocationRepository locations, RainfallRecordRepository rainfall,
                                  IncidentRepository incidents, RiskAssessmentRepository assessments,
                                  ConfigRepository config, ApplicationEventPublisher events,
                                  @Value("${mm.risk.rain-stale-hours:3}") long rainStaleHours) {
        this.locations = locations;
        this.rainfall = rainfall;
        this.incidents = incidents;
        this.assessments = assessments;
        this.config = config;
        this.events = events;
        this.rainStaleHours = rainStaleHours;
    }

    @Transactional
    public RiskAssessment assess(Location loc) {
        Instant now = Instant.now();
        Long id = loc.getId();
        Map<String, Double> in = new LinkedHashMap<>();
        Map<String, String> why = new HashMap<>();

        // P: latest rainfall reading. A missing or stale reading is flagged and excluded.
        RainfallRecord rain = rainfall.findFirstByLocationIdOrderByRecordedAtDesc(id).orElse(null);
        if (rain == null) {
            in.put("P", null);
            why.put("P", "no rainfall reading on record");
        } else {
            long ageHours = Duration.between(rain.getRecordedAt(), now).toHours();
            if (ageHours >= rainStaleHours) {
                in.put("P", null);
                why.put("P", "last rainfall reading is " + ageHours + " h old (stale)");
            } else {
                in.put("P", RiskMath.normaliseRain(rain.getMmPerHr()));
            }
        }

        // H: verified, non-duplicate reports in the last 90 days
        long history = incidents.countByLocationIdAndStatusAndDuplicateOfIsNullAndReportedAtAfter(
                id, IncidentStatus.VERIFIED, now.minus(HISTORY_WINDOW));
        in.put("H", RiskMath.normaliseHistory(history));

        // B: verified blockages in the last 14 days. An inspection or repair clears older blockage evidence.
        Instant blockageSince = now.minus(BLOCKAGE_WINDOW);
        if (loc.getLastInspectionAt() != null && loc.getLastInspectionAt().isAfter(blockageSince)) {
            blockageSince = loc.getLastInspectionAt();
        }
        long blockages = incidents.countByLocationIdAndStatusAndTypeAndDuplicateOfIsNullAndReportedAtAfter(
                id, IncidentStatus.VERIFIED, IncidentType.BLOCKAGE, blockageSince);
        boolean inspectedRecently = loc.getLastInspectionAt() != null
                && loc.getLastInspectionAt().isAfter(now.minus(BLOCKAGE_WINDOW));
        if (blockages > 0) {
            in.put("B", RiskMath.normaliseBlockage(blockages));
        } else if (inspectedRecently) {
            in.put("B", 0.0);                                  // inspected recently and nothing found
        } else {
            in.put("B", null);
            why.put("B", "no verified blockage report or inspection in the last 14 days");
        }

        // D: days overdue for inspection (never inspected = worst case)
        Long daysSince = loc.getLastInspectionAt() == null
                ? null : Duration.between(loc.getLastInspectionAt(), now).toDays();
        in.put("D", RiskMath.normaliseDrainage(daysSince, loc.getInspectionIntervalDays()));

        // I: impact on critical access
        in.put("I", RiskMath.clamp(loc.getImpactScore()));

        RiskMath.Result r = RiskMath.compute(in, why, weights());

        RiskAssessment a = new RiskAssessment();
        a.setLocation(loc);
        a.setScore(r.score());
        a.setLevel(r.level());
        a.setContribP(r.contributions().get("P"));
        a.setContribH(r.contributions().get("H"));
        a.setContribB(r.contributions().get("B"));
        a.setContribD(r.contributions().get("D"));
        a.setContribI(r.contributions().get("I"));
        String flags = String.join("\n", r.flags());
        a.setFlags(flags.length() > 2000 ? flags.substring(0, 2000) : flags);
        a.setComputedAt(now);
        RiskAssessment saved = assessments.save(a);

        events.publishEvent(new RiskAssessedEvent(loc, saved));   // work orders react to this
        return saved;
    }

    @Transactional
    public List<RiskAssessment> assessAll() {
        return locations.findAll().stream().map(this::assess).toList();
    }

    /** The newest stored result, or a fresh one if this location has never been scored. */
    @Transactional
    public RiskAssessment latestOrAssess(Location loc) {
        return assessments.findFirstByLocationIdOrderByComputedAtDesc(loc.getId())
                .orElseGet(() -> assess(loc));
    }

    /** Weights come from the config table (keys weight.P ... weight.I); defaults are used if not set. */
    private Map<String, Double> weights() {
        Map<String, Double> w = new LinkedHashMap<>(RiskMath.DEFAULT_WEIGHTS);
        for (String k : RiskMath.FACTORS) {
            config.findById("weight." + k).ifPresent(e -> {
                try {
                    w.put(k, Double.parseDouble(e.getValue()));
                } catch (NumberFormatException ignored) {
                    // keep the default weight
                }
            });
        }
        return w;
    }
}