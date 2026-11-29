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
@Table(name = "work_orders")
public class WorkOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "location_id")
    private Location location;
    @Column(nullable = false, length = 150)
    private String title;
    @Column(nullable = false)
    private double priority;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private WorkOrderStatus status = WorkOrderStatus.OPEN;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "completed_at")
    private Instant completedAt;
    @Column(name = "risk_before")
    private Double riskBefore;
    @Column(name = "risk_after")
    private Double riskAfter;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Location getLocation() { return location; }
    public void setLocation(Location location) { this.location = location; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public double getPriority() { return priority; }
    public void setPriority(double priority) { this.priority = priority; }
    public WorkOrderStatus getStatus() { return status; }
    public void setStatus(WorkOrderStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public Double getRiskBefore() { return riskBefore; }
    public void setRiskBefore(Double riskBefore) { this.riskBefore = riskBefore; }
    public Double getRiskAfter() { return riskAfter; }
    public void setRiskAfter(Double riskAfter) { this.riskAfter = riskAfter; }
}