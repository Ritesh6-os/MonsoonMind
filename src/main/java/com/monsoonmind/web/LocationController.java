package com.monsoonmind.web;

import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.monsoonmind.domain.Location;
import com.monsoonmind.domain.RiskAssessment;
import com.monsoonmind.domain.RiskLevel;
import com.monsoonmind.repository.LocationRepository;
import com.monsoonmind.service.IncidentService;
import com.monsoonmind.service.RiskCalculationService;

@RestController
@RequestMapping("/api/locations")
public class LocationController {

    public record LocationResponse(Long id, String name, String ward, double lat, double lng, int impactScore,
                                   Double riskScore, RiskLevel riskLevel, List<String> flags, Instant computedAt) {}

    public record Explanation(Double score, RiskLevel level, Map<String, Double> contributions,
                              List<String> flags, List<IncidentResponse> recentIncidents) {}

    private final LocationRepository locations;
    private final RiskCalculationService risk;
    private final IncidentService incidents;

    public LocationController(LocationRepository locations, RiskCalculationService risk, IncidentService incidents) {
        this.locations = locations;
        this.risk = risk;
        this.incidents = incidents;
    }

    @GetMapping
    public List<LocationResponse> list() {
        return locations.findAll().stream().map(l -> {
            RiskAssessment a = risk.latestOrAssess(l);
            return new LocationResponse(l.getId(), l.getName(), l.getWard(), l.getLat(), l.getLng(),
                    l.getImpactScore(), a.getScore(), a.getLevel(), splitFlags(a.getFlags()), a.getComputedAt());
        }).toList();
    }

    /** Why a location has its score: each factor's contribution, data-quality flags, and recent public reports. */
    @GetMapping("/{id}/explanation")
    public Explanation explain(@PathVariable Long id) {
        Location l = locations.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Location not found."));
        RiskAssessment a = risk.latestOrAssess(l);
        Map<String, Double> contributions = new LinkedHashMap<>();
        contributions.put("P", a.getContribP());
        contributions.put("H", a.getContribH());
        contributions.put("B", a.getContribB());
        contributions.put("D", a.getContribD());
        contributions.put("I", a.getContribI());
        return new Explanation(a.getScore(), a.getLevel(), contributions, splitFlags(a.getFlags()),
                incidents.list(null, false, null, id));
    }

    private static List<String> splitFlags(String flags) {
        if (flags == null || flags.isBlank()) return List.of();
        return Arrays.asList(flags.split("\n"));
    }
}