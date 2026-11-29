package com.monsoonmind.service;

import com.monsoonmind.analysis.ImageValidator;
import com.monsoonmind.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.regex.Pattern;

/** Validates, cleans and stores uploaded photos under random UUID file names. */
@Service
public class PhotoStorageService {

    public record StoredPhoto(String fileName, Path path) {}

    private static final Pattern SAFE_NAME = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png)");

    private final Path dir;
    private final ImageValidator validator;

    public PhotoStorageService(@Value("${mm.photo-dir:./uploads}") String photoDir,
                               ImageValidator validator) throws IOException {
        this.dir = Path.of(photoDir).toAbsolutePath().normalize();
        this.validator = validator;
        Files.createDirectories(dir);
    }

    /** Returns null when no photo was sent. Throws a 400 error if the photo is not acceptable. */
    public StoredPhoto store(MultipartFile file) {
        if (file == null || file.isEmpty()) return null;
        if (file.getSize() > ImageValidator.MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Photo must be 3 MB or smaller.");
        }
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The photo could not be read.");
        }
        ImageValidator.ValidatedImage valid = validator.validate(data);
        byte[] clean = validator.reencode(valid);          // metadata (GPS etc.) is gone after this

        String name = UUID.randomUUID() + "." + valid.format();
        Path target = dir.resolve(name);
        try {
            Files.write(target, clean, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The photo could not be saved.");
        }
        return new StoredPhoto(name, target);
    }

    /** Only accepts names we generated ourselves, so nobody can ask for "../../secret". */
    public Path resolve(String fileName) {
        if (fileName == null || !SAFE_NAME.matcher(fileName).matches()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Photo not found.");
        }
        Path p = dir.resolve(fileName).normalize();
        if (!p.startsWith(dir) || !Files.isRegularFile(p)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Photo not found.");
        }
        return p;
    }
}