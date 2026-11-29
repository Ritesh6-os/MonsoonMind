package com.monsoonmind.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.monsoonmind.domain.HotspotCluster;
import com.monsoonmind.domain.Incident;
import com.monsoonmind.domain.Location;

/** Placeholder until the real clustering is written. The real one will be annotated @Primary. */
@Service
public class StubHotspotService implements HotspotService {
    @Override
    public List<HotspotCluster> detect(List<Incident> verifiedRecent, List<Location> locations) {
        return List.of();
    }
}