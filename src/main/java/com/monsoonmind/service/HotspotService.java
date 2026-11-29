package com.monsoonmind.service;

import java.util.List;

import com.monsoonmind.domain.HotspotCluster;
import com.monsoonmind.domain.Incident;
import com.monsoonmind.domain.Location;

public interface HotspotService {
    /** Locations arrive with currentRiskScore filled in (may be null if not calculable). */
    List<HotspotCluster> detect(List<Incident> verifiedRecent, List<Location> locations);
}