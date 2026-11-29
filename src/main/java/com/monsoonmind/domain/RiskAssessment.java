package com.monsoonmind.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "risk_assessments")
public class RiskAssessment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "location_id")
    private Location location;
    /** null when every input was missing. */
    private Double score;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private RiskLevel level;

    // Weighted contribution of each factor to the score. null = that input was missing and excluded.
    @Column(name = "contrib_p") private Double contribP;
    @Column(name = "contrib_h") private Double contribH;
    @Column(name = "contrib_b") private Double contribB;
    @Column(name = "contrib_d") private Double contribD;
    @Column(name = "contrib_i") private Double contribI;

    /** Data-quality flags, one per line. */
    @Column(length = 2000)
    private String flags;
    @Column(name = "computed_at", nullable = false)
    private Instant computedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Location getLocation() { return location; }
    public void setLocation(Location location) { this.location = location; }
    public Double getScore() { return score; }
    public void setScore(Double score) { this.score = score; }
    public RiskLevel getLevel() { return level; }
    public void setLevel(RiskLevel level) { this.level = level; }
    public Double getContribP() { return contribP; }
    public void setContribP(Double v) { this.contribP = v; }
    public Double getContribH() { return contribH; }
    public void setContribH(Double v) { this.contribH = v; }
    public Double getContribB() { return contribB; }
    public void setContribB(Double v) { this.contribB = v; }
    public Double getContribD() { return contribD; }
    public void setContribD(Double v) { this.contribD = v; }
    public Double getContribI() { return contribI; }
    public void setContribI(Double v) { this.contribI = v; }
    public String getFlags() { return flags; }
    public void setFlags(String flags) { this.flags = flags; }
    public Instant getComputedAt() { return computedAt; }
    public void setComputedAt(Instant computedAt) { this.computedAt = computedAt; }
}