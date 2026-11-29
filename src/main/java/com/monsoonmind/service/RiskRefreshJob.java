package com.monsoonmind.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Re-scores every location regularly, so stale rainfall readings are noticed even when nobody reports anything. */
@Component
public class RiskRefreshJob {

    private static final Logger log = LoggerFactory.getLogger(RiskRefreshJob.class);
    private final RiskCalculationService risk;

    public RiskRefreshJob(RiskCalculationService risk) {
        this.risk = risk;
    }

    // Runs every mm.risk.refresh-minutes minutes (default 10)
    @Scheduled(fixedDelayString = "PT${mm.risk.refresh-minutes:10}M",
               initialDelayString = "PT${mm.risk.refresh-minutes:10}M")
    public void refresh() {
        try {
            int n = risk.assessAll().size();
            log.info("Refreshed risk scores for {} locations.", n);
        } catch (RuntimeException e) {
            log.warn("Risk refresh failed: {}", e.getMessage());
        }
    }
}