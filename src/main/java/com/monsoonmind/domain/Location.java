package com.monsoonmind.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

@Entity
@Table(name = "locations")
public class Location {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 100)
    private String name;
    @Column(nullable = false, length = 50)
    private String ward;
    @Column(nullable = false)
    private double lat;
    @Column(nullable = false)
    private double lng;
    /** 0-100: how much a failure here hurts critical access (hospital road = high). */
    @Column(name = "impact_score", nullable = false)
    private int impactScore;
    /** null = never inspected (treated as the worst case by the risk service). */
    @Column(name = "last_inspection_at")
    private Instant lastInspectionAt;
    /** How often this location should be inspected. Used to work out "days overdue". */
    @Column(name = "inspection_interval_days", nullable = false)
    private int inspectionIntervalDays = 30;

    /** Not stored in the database. The service fills it in before calling HotspotService. */
    @Transient
    private Double currentRiskScore;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getWard() { return ward; }
    public void setWard(String ward) { this.ward = ward; }
    public double getLat() { return lat; }
    public void setLat(double lat) { this.lat = lat; }
    public double getLng() { return lng; }
    public void setLng(double lng) { this.lng = lng; }
    public int getImpactScore() { return impactScore; }
    public void setImpactScore(int impactScore) { this.impactScore = impactScore; }
    public Instant getLastInspectionAt() { return lastInspectionAt; }
    public void setLastInspectionAt(Instant lastInspectionAt) { this.lastInspectionAt = lastInspectionAt; }
    public int getInspectionIntervalDays() { return inspectionIntervalDays; }
    public void setInspectionIntervalDays(int d) { this.inspectionIntervalDays = d; }
    public Double getCurrentRiskScore() { return currentRiskScore; }
    public void setCurrentRiskScore(Double currentRiskScore) { this.currentRiskScore = currentRiskScore; }
}