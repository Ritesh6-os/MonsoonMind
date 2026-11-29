package com.monsoonmind.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.monsoonmind.domain.ImageAnalysisResult;
import com.monsoonmind.domain.Incident;
import com.monsoonmind.domain.IncidentStatus;
import com.monsoonmind.domain.IncidentType;
import com.monsoonmind.domain.Location;
import com.monsoonmind.domain.Role;
import com.monsoonmind.repository.IncidentRepository;
import com.monsoonmind.repository.LocationRepository;
import com.monsoonmind.repository.UserRepository;
import com.monsoonmind.security.AppPrincipal;
import com.monsoonmind.web.ApiException;
import com.monsoonmind.web.IncidentResponse;

@Service
public class IncidentService {

    private static final Logger log = LoggerFactory.getLogger(IncidentService.class);

    private final IncidentRepository incidents;
    private final LocationRepository locations;
    private final UserRepository users;
    private final PhotoStorageService photos;
    private final ImageAnalysisService analysis;
    private final int duplicateWindowMinutes;
    private final double duplicateRadiusM;

    public IncidentService(IncidentRepository incidents, LocationRepository locations, UserRepository users,
                           PhotoStorageService photos, ImageAnalysisService analysis,
                           @Value("${mm.duplicate.window-minutes:30}") int duplicateWindowMinutes,
                           @Value("${mm.duplicate.radius-m:150}") double duplicateRadiusM) {
        this.incidents = incidents;
        this.locations = locations;
        this.users = users;
        this.photos = photos;
        this.analysis = analysis;
        this.duplicateWindowMinutes = duplicateWindowMinutes;
        this.duplicateRadiusM = duplicateRadiusM;
    }

    @Transactional
    public Incident create(long userId, long locationId, IncidentType type, Integer depthCm,
                           String description, Double lat, Double lng, MultipartFile photo) {
        Location loc = locations.findById(locationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Location not found."));
        if (depthCm != null && (depthCm < 0 || depthCm > 300)) throw bad("Depth must be between 0 and 300 cm.");
        if ((lat == null) != (lng == null)) throw bad("Send both latitude and longitude, or neither.");
        double useLat = lat != null ? lat : loc.getLat();
        double useLng = lng != null ? lng : loc.getLng();
        if (useLat < -90 || useLat > 90 || useLng < -180 || useLng > 180) throw bad("Coordinates are out of range.");

        String desc = description == null ? null : description.trim();
        if (desc != null && desc.length() > 500) throw bad("Description must be 500 characters or fewer.");
        if (desc != null && desc.isEmpty()) desc = null;

        // Check and store the photo only after the simple checks above have passed
        PhotoStorageService.StoredPhoto stored = photos.store(photo);

        Instant now = Instant.now();
        Incident duplicateOf = findDuplicate(loc.getId(), type, useLat, useLng, now);

        Incident inc = new Incident();
        inc.setLocation(loc);
        inc.setReporter(users.getReferenceById(userId));
        inc.setType(type);
        inc.setDepthCm(depthCm);
        inc.setDescription(desc);
        inc.setLat(useLat);
        inc.setLng(useLng);
        inc.setStatus(IncidentStatus.PENDING);        // only an official can verify
        inc.setDuplicateOf(duplicateOf == null ? null : duplicateOf.getId());
        inc.setReportedAt(now);

        if (stored != null) {
            inc.setPhotoFile(stored.fileName());
            runAnalysis(inc, stored);
        }
        return incidents.save(inc);
    }

    /** Same location and type, within the time window and the distance radius. Returns the earliest match. */
    private Incident findDuplicate(Long locationId, IncidentType type, double lat, double lng, Instant now) {
        Instant since = now.minus(Duration.ofMinutes(duplicateWindowMinutes));
        return incidents
                .findByLocationIdAndTypeAndStatusNotAndDuplicateOfIsNullAndReportedAtAfter(
                        locationId, type, IncidentStatus.REJECTED, since)
                .stream()
                .filter(i -> GeoUtil.distanceMeters(lat, lng, i.getLat(), i.getLng()) <= duplicateRadiusM)
                .min(Comparator.comparing(Incident::getReportedAt))
                .orElse(null);
    }

    /** The analysis is only advice. If it fails, the report is still saved. */
    private void runAnalysis(Incident inc, PhotoStorageService.StoredPhoto stored) {
        try {
            ImageAnalysisResult r = analysis.analyze(stored.path());
            inc.setImageQualityOk(r.qualityOk());
            inc.setWaterLikelihood(r.waterLikelihood());
            String hint = r.hint();
            if (hint != null && hint.length() > 300) hint = hint.substring(0, 297) + "...";
            inc.setImageHint(hint);
        } catch (RuntimeException e) {
            log.warn("Image analysis failed for {}: {}", stored.fileName(), e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<IncidentResponse> list(AppPrincipal user, boolean mine, IncidentStatus status, Long locationId) {
        boolean staff = user != null && (user.getRole() == Role.OFFICIAL || user.getRole() == Role.ADMIN);
        Instant now = Instant.now();
        List<Incident> list;

        if (mine) {
            if (user == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "Please log in.");
            list = incidents.findByReporterIdOrderByReportedAtDesc(user.getId());
        } else if (staff) {
            list = incidents.findAll(Sort.by(Sort.Direction.DESC, "reportedAt"));
        } else {
            if (status == IncidentStatus.PENDING) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Only officials can list pending reports.");
            }
            // Public map: no rejected, no duplicates, last 48 hours only
            Instant cutoff = now.minus(Duration.ofHours(48));
            list = incidents.findByReportedAtAfterOrderByReportedAtDesc(cutoff).stream()
                    .filter(i -> i.getStatus() != IncidentStatus.REJECTED && i.getDuplicateOf() == null)
                    .toList();
        }

        boolean privateView = staff || mine;
        return list.stream()
                .filter(i -> status == null || i.getStatus() == status)
                .filter(i -> locationId == null || i.getLocation().getId().equals(locationId))
                .map(i -> toResponse(i, privateView, now))
                .toList();
    }

    @Transactional(readOnly = true)
    public String photoFileOf(long incidentId) {
        Incident i = incidents.findById(incidentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Report not found."));
        if (i.getPhotoFile() == null) throw new ApiException(HttpStatus.NOT_FOUND, "This report has no photo.");
        return i.getPhotoFile();
    }

    /** Public so the review service can reuse it. Private fields are hidden unless privateView is true. */
    public IncidentResponse toResponse(Incident i, boolean privateView, Instant now) {
        return new IncidentResponse(
                i.getId(), i.getLocation().getId(), i.getType(), i.getDepthCm(), i.getDescription(),
                privateView ? i.getPhotoFile() : null,
                i.getLat(), i.getLng(), i.getStatus(), i.getDuplicateOf(), i.getReportedAt(),
                Duration.between(i.getReportedAt(), now).toMinutes(),
                i.getVerifiedAt(),
                privateView && i.getReporter() != null ? i.getReporter().getId() : null,
                privateView && i.getVerifiedBy() != null ? i.getVerifiedBy().getId() : null,
                privateView ? i.getImageQualityOk() : null,
                privateView ? i.getWaterLikelihood() : null,
                privateView ? i.getImageHint() : null);
    }

    private static ApiException bad(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }
}