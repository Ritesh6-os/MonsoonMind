package com.monsoonmind.ai;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.monsoonmind.security.AppPrincipal;

@RestController
@RequestMapping("/api/incidents")
public class AiAssessmentController {

    private final AiAssessmentService service;

    public AiAssessmentController(AiAssessmentService service) {
        this.service = service;
    }

    /**
     * Creates (or returns the saved) AI assessment for a report.
     * Only the person who filed it, or an OFFICIAL/ADMIN, may call this. Officials can add ?refresh=true to redo it.
     */
    @PostMapping("/{id}/ai-assessment")
    public AiAssessmentDto assess(@PathVariable Long id,
                                  @RequestParam(defaultValue = "false") boolean refresh,
                                  @AuthenticationPrincipal AppPrincipal user) {
        return service.assess(id, user, refresh);
    }
}