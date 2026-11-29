package com.monsoonmind.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.monsoonmind.domain.IncidentStatus;
import com.monsoonmind.domain.Location;
import com.monsoonmind.domain.MaintenanceHistory;
import com.monsoonmind.domain.RiskAssessment;
import com.monsoonmind.domain.WorkOrder;
import com.monsoonmind.domain.WorkOrderStatus;
import com.monsoonmind.repository.IncidentRepository;
import com.monsoonmind.repository.LocationRepository;
import com.monsoonmind.repository.MaintenanceHistoryRepository;
import com.monsoonmind.repository.WorkOrderRepository;
import com.monsoonmind.web.ApiException;
import com.monsoonmind.web.WorkOrderResponse;

/**
 * Work orders are created automatically when a location's score reaches the threshold
 * (one open order per location). Completing an order records maintenance history, resets the
 * location's last inspection time, and recalculates the risk so we can see whether the repair helped.
 */
@Service
public class WorkOrderService {

    private static final List<WorkOrderStatus> ACTIVE = List.of(WorkOrderStatus.OPEN, WorkOrderStatus.IN_PROGRESS);

    private final WorkOrderRepository orders;
    private final MaintenanceHistoryRepository history;
    private final LocationRepository locations;
    private final IncidentRepository incidents;
    private final RiskCalculationService risk;
    private final ConfigService config;

    public WorkOrderService(WorkOrderRepository orders, MaintenanceHistoryRepository history,
                            LocationRepository locations, IncidentRepository incidents,
                            RiskCalculationService risk, ConfigService config) {
        this.orders = orders;
        this.history = history;
        this.locations = locations;
        this.incidents = incidents;
        this.risk = risk;
        this.config = config;
    }

    /** Runs automatically every time a risk score is calculated. */
    @EventListener
    @Transactional
    public void onRiskAssessed(RiskAssessedEvent event) {
        RiskAssessment a = event.assessment();
        Location loc = event.location();
        if (a.getScore() == null || a.getScore() < config.workOrderThreshold()) return;
        if (orders.existsByLocationIdAndStatusIn(loc.getId(), ACTIVE)) return;   // one open order per location

        long verifiedHistory = incidents.countByLocationIdAndStatusAndDuplicateOfIsNullAndReportedAtAfter(
                loc.getId(), IncidentStatus.VERIFIED, Instant.now().minus(Duration.ofDays(90)));
        double historyScore = RiskMath.normaliseHistory(verifiedHistory);

        // priority = w_urgency * score + w_impact * impact + w_history * history (all on a 0-100 scale)
        double priority = config.priorityWeightUrgency() * a.getScore()
                + config.priorityWeightImpact() * loc.getImpactScore()
                + config.priorityWeightHistory() * historyScore;

        WorkOrder wo = new WorkOrder();
        wo.setLocation(loc);
        wo.setTitle(titleFor(a));
        wo.setPriority(RiskMath.round1(RiskMath.clamp(priority)));
        wo.setStatus(WorkOrderStatus.OPEN);
        wo.setCreatedAt(Instant.now());
        wo.setRiskBefore(a.getScore());
        orders.save(wo);
    }

    @Transactional(readOnly = true)
    public List<WorkOrderResponse> list() {
        return orders.findAllByOrderByPriorityDesc().stream().map(WorkOrderService::toResponse).toList();
    }

    @Transactional
    public WorkOrderResponse setStatus(long id, WorkOrderStatus target) {
        if (target != WorkOrderStatus.IN_PROGRESS && target != WorkOrderStatus.DONE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Status must be IN_PROGRESS or DONE.");
        }
        WorkOrder wo = orders.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Work order not found."));
        if (wo.getStatus() == WorkOrderStatus.DONE) {
            throw new ApiException(HttpStatus.CONFLICT, "This work order is already done.");
        }
        if (wo.getStatus() == target) {
            throw new ApiException(HttpStatus.CONFLICT, "This work order is already " + target + ".");
        }
        if (target == WorkOrderStatus.IN_PROGRESS) {
            wo.setStatus(WorkOrderStatus.IN_PROGRESS);
            return toResponse(orders.save(wo));
        }
        complete(wo);
        return toResponse(wo);
    }

    private void complete(WorkOrder wo) {
        Instant now = Instant.now();
        wo.setStatus(WorkOrderStatus.DONE);
        wo.setCompletedAt(now);
        orders.saveAndFlush(wo);

        Location loc = wo.getLocation();
        MaintenanceHistory h = new MaintenanceHistory();
        h.setLocation(loc);
        h.setWorkOrder(wo);
        h.setAction(wo.getTitle());
        h.setPerformedAt(now);
        history.save(h);

        loc.setLastInspectionAt(now);        // the repair counts as an inspection
        locations.saveAndFlush(loc);

        RiskAssessment after = risk.assess(loc);   // recalculate to see whether the repair helped
        wo.setRiskAfter(after.getScore());
    }

    /** A simple rule: the biggest repairable factor decides what the crew is asked to do. */
    private static String titleFor(RiskAssessment a) {
        double b = nz(a.getContribB()), d = nz(a.getContribD()), h = nz(a.getContribH());
        if (b == 0 && d == 0 && h == 0) return "Inspect location before the next heavy rain";
        if (b >= d && b >= h) return "Clear blocked drain or culvert";
        if (d >= h) return "Inspect and clean overdue drain line";
        return "Assess drainage capacity (repeated flooding)";
    }

    private static double nz(Double v) {
        return v == null ? 0 : v;
    }

    private static WorkOrderResponse toResponse(WorkOrder w) {
        return new WorkOrderResponse(w.getId(), w.getLocation().getId(), w.getLocation().getName(), w.getTitle(),
                w.getPriority(), w.getStatus(), w.getCreatedAt(), w.getCompletedAt(), w.getRiskBefore(), w.getRiskAfter());
    }
}