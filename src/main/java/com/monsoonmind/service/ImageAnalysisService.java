package com.monsoonmind.service;

import java.nio.file.Path;

import com.monsoonmind.domain.ImageAnalysisResult;

public interface ImageAnalysisService {
    ImageAnalysisResult analyze(Path photo);
}