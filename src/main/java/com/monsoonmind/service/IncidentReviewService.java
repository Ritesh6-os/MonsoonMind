package com.monsoonmind.service;

import com.monsoonmind.domain.Incident;
import com.monsoonmind.domain.IncidentStatus;
import com.monsoonmind.repository.IncidentRepository;
import com.monsoonmind.repository.UserRepository;
import com.monsoonmind.web.ApiException;
import com.monsoonmind.web.IncidentResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** An official verifies or rejects a pending report. Either way, that location's risk is recalculated. */
@Service
public class IncidentReviewService {

    private final IncidentRepository incidents;
    private final UserRepository users;
    private final RiskCalculationService risk;
    private final IncidentService incidentService;

    public IncidentReviewService(IncidentRepository incidents, UserRepository users,
                                 RiskCalculationService risk, IncidentService incidentService) {
        this.incidents = incidents;
        this.users = users;
        this.risk = risk;
        this.incidentService = incidentService;
    }

    @Transactional
    public IncidentResponse decide(long incidentId, long userId, IncidentStatus decision) {
        Incident inc = incidents.findById(incidentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Report " + incidentId + " not found."));
        if (inc.getStatus() != IncidentStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Report is already " + inc.getStatus() + ".");
        }
        Instant now = Instant.now();
        inc.setStatus(decision);
        inc.setVerifiedBy(users.getReferenceById(userId));
        inc.setVerifiedAt(now);
        incidents.saveAndFlush(inc);

        risk.assess(inc.getLocation());      // new score, and a work order if it crossed the threshold
        return incidentService.toResponse(inc, true, now);
    }
}