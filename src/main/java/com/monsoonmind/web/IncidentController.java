package com.monsoonmind.web;

import java.util.List;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.monsoonmind.domain.Incident;
import com.monsoonmind.domain.IncidentStatus;
import com.monsoonmind.domain.IncidentType;
import com.monsoonmind.security.AppPrincipal;
import com.monsoonmind.service.ComplaintPdfService;
import com.monsoonmind.service.IncidentReviewService;
import com.monsoonmind.service.IncidentService;
import com.monsoonmind.service.PhotoStorageService;

@RestController
@RequestMapping("/api/incidents")
public class IncidentController {

    /** What POST /api/incidents answers: {id, status, duplicateOf, imageHint?} */
    public record CreateIncidentResponse(Long id, IncidentStatus status, Long duplicateOf, String imageHint) {}

    private final IncidentService service;
    private final IncidentReviewService review;
    private final PhotoStorageService photos;
    private final ComplaintPdfService pdfs;

    public IncidentController(IncidentService service, IncidentReviewService review,
                              PhotoStorageService photos, ComplaintPdfService pdfs) {
        this.service = service;
        this.review = review;
        this.photos = photos;
        this.pdfs = pdfs;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CreateIncidentResponse create(@AuthenticationPrincipal AppPrincipal user,
                                         @RequestParam Long locationId,
                                         @RequestParam IncidentType type,
                                         @RequestParam(required = false) Integer depthCm,
                                         @RequestParam(required = false) String description,
                                         @RequestParam(required = false) Double lat,
                                         @RequestParam(required = false) Double lng,
                                         @RequestPart(value = "photo", required = false) MultipartFile photo) {
        Incident inc = service.create(user.getId(), locationId, type, depthCm, description, lat, lng, photo);
        return new CreateIncidentResponse(inc.getId(), inc.getStatus(), inc.getDuplicateOf(), inc.getImageHint());
    }

    @GetMapping
    public List<IncidentResponse> list(@AuthenticationPrincipal AppPrincipal user,
                                       @RequestParam(defaultValue = "false") boolean mine,
                                       @RequestParam(required = false) IncidentStatus status,
                                       @RequestParam(required = false) Long locationId) {
        return service.list(user, mine, status, locationId);
    }

    @PostMapping("/{id}/verify")
    @PreAuthorize("hasAnyRole('OFFICIAL','ADMIN')")
    public IncidentResponse verify(@PathVariable Long id, @AuthenticationPrincipal AppPrincipal user) {
        return review.decide(id, user.getId(), IncidentStatus.VERIFIED);
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('OFFICIAL','ADMIN')")
    public IncidentResponse reject(@PathVariable Long id, @AuthenticationPrincipal AppPrincipal user) {
        return review.decide(id, user.getId(), IncidentStatus.REJECTED);
    }

    /** Photos are private: officials and admins only. */
    @GetMapping("/{id}/photo")
    @PreAuthorize("hasAnyRole('OFFICIAL','ADMIN')")
    public ResponseEntity<Resource> photo(@PathVariable Long id) {
        String fileName = service.photoFileOf(id);
        Resource file = new FileSystemResource(photos.resolve(fileName));
        MediaType type = fileName.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(type)
                .header("X-Content-Type-Options", "nosniff")
                .header("Cache-Control", "private, max-age=300")
                .body(file);
    }

    /** The complaint as a PDF. Allowed for the person who filed it and for officials/admins. */
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id, @AuthenticationPrincipal AppPrincipal user) {
        ComplaintPdfService.PdfFile file = pdfs.build(id, user);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Cache-Control", "private, no-store")
                .body(file.bytes());
    }
}