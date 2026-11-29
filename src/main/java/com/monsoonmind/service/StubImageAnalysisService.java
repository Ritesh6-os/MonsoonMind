package com.monsoonmind.service;

import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Service;

import com.monsoonmind.domain.ImageAnalysisResult;

/** Placeholder until the real analyser is written. The real one will be annotated @Primary. */
@Service
public class StubImageAnalysisService implements ImageAnalysisService {
    @Override
    public ImageAnalysisResult analyze(Path photo) {
        return new ImageAnalysisResult(true, List.of(), null,
                "Automated hint (stub): no real image analysis yet. A human still verifies this report.");
    }
}