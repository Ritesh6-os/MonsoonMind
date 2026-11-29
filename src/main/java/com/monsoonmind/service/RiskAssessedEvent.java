package com.monsoonmind.service;

import com.monsoonmind.domain.Location;
import com.monsoonmind.domain.RiskAssessment;

/** Published every time a location's risk is calculated. Work orders listen for it. */
public record RiskAssessedEvent(Location location, RiskAssessment assessment) {}