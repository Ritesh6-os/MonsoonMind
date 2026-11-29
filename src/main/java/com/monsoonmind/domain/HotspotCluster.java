package com.monsoonmind.domain;

import java.util.List;

public record HotspotCluster(
        long clusterId,
        double centerLat,
        double centerLng,
        int incidentCount,
        List<Long> locationIds,
        Double avgRisk,
        String suggestedAction) {}