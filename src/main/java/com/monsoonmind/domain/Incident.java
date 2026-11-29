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
@Table(name = "incidents")
public class Incident {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "location_id")
    private Location location;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "reporter_id")
    private User reporter;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private IncidentType type;
    @Column(name = "depth_cm")
    private Integer depthCm;
    @Column(length = 500)
    private String description;
    /** UUID file name only, never the user's original file name. */
    @Column(name = "photo_file", length = 100)
    private String photoFile;
    @Column(nullable = false)
    private double lat;
    @Column(nullable = false)
    private double lng;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private IncidentStatus status = IncidentStatus.PENDING;
    @Column(name = "duplicate_of")
    private Long duplicateOf;
    @Column(name = "reported_at", nullable = false)
    private Instant reportedAt;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "verified_by")
    private User verifiedBy;
    @Column(name = "verified_at")
    private Instant verifiedAt;

    // Image analysis output (all optional, advisory only)
    @Column(name = "image_quality_ok")
    private Boolean imageQualityOk;
    @Column(name = "water_likelihood")
    private Double waterLikelihood;
    @Column(name = "image_hint", length = 300)
    private String imageHint;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Location getLocation() { return location; }
    public void setLocation(Location location) { this.location = location; }
    public User getReporter() { return reporter; }
    public void setReporter(User reporter) { this.reporter = reporter; }
    public IncidentType getType() { return type; }
    public void setType(IncidentType type) { this.type = type; }
    public Integer getDepthCm() { return depthCm; }
    public void setDepthCm(Integer depthCm) { this.depthCm = depthCm; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPhotoFile() { return photoFile; }
    public void setPhotoFile(String photoFile) { this.photoFile = photoFile; }
    public double getLat() { return lat; }
    public void setLat(double lat) { this.lat = lat; }
    public double getLng() { return lng; }
    public void setLng(double lng) { this.lng = lng; }
    public IncidentStatus getStatus() { return status; }
    public void setStatus(IncidentStatus status) { this.status = status; }
    public Long getDuplicateOf() { return duplicateOf; }
    public void setDuplicateOf(Long duplicateOf) { this.duplicateOf = duplicateOf; }
    public Instant getReportedAt() { return reportedAt; }
    public void setReportedAt(Instant reportedAt) { this.reportedAt = reportedAt; }
    public User getVerifiedBy() { return verifiedBy; }
    public void setVerifiedBy(User verifiedBy) { this.verifiedBy = verifiedBy; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(Instant verifiedAt) { this.verifiedAt = verifiedAt; }
    public Boolean getImageQualityOk() { return imageQualityOk; }
    public void setImageQualityOk(Boolean imageQualityOk) { this.imageQualityOk = imageQualityOk; }
    public Double getWaterLikelihood() { return waterLikelihood; }
    public void setWaterLikelihood(Double waterLikelihood) { this.waterLikelihood = waterLikelihood; }
    public String getImageHint() { return imageHint; }
    public void setImageHint(String imageHint) { this.imageHint = imageHint; }
}