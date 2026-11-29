package com.monsoonmind.analysis;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.monsoonmind.web.ApiException;

/**
 * Checks that an uploaded file really is a JPG or PNG (by its first bytes, not its name or the
 * browser's claim), enforces size limits, and re-encodes the picture, which drops all hidden
 * metadata such as EXIF GPS coordinates.
 *
 * Known limit: re-encoding also drops the EXIF "rotate" flag, so some phone photos may look sideways.
 */
@Component
public class ImageValidator {

    public static final long MAX_BYTES = 3L * 1024 * 1024;
    public static final int MAX_SIDE_PX = 6000;
    public static final long MAX_PIXELS = 25_000_000L;

    public record ValidatedImage(BufferedImage image, String format) {}

    public ValidatedImage validate(byte[] data) {
        if (data == null || data.length == 0) throw bad("The photo file is empty.");
        if (data.length > MAX_BYTES) throw bad("Photo must be 3 MB or smaller.");
        String format = detectFormat(data);
        if (format == null) throw bad("Photo must be a real JPG or PNG image.");

        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw bad("Photo must be a real JPG or PNG image.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                String name = reader.getFormatName().toLowerCase();
                boolean matches = (format.equals("jpg") && name.contains("jpeg")) || (format.equals("png") && name.contains("png"));
                if (!matches) throw bad("Photo must be a real JPG or PNG image.");

                // Read the size from the header first, so a huge image cannot use up all memory
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w > MAX_SIDE_PX || h > MAX_SIDE_PX || (long) w * h > MAX_PIXELS) {
                    throw bad("Photo dimensions are too large (maximum 6000 pixels per side).");
                }
                BufferedImage img = reader.read(0);
                if (img == null) throw bad("The photo could not be read.");
                return new ValidatedImage(img, format);
            } finally {
                reader.dispose();
            }
        } catch (ApiException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw bad("The photo could not be read. Try another JPG or PNG.");
        }
    }

    /** Writes the picture out again from its pixels only. Nothing else survives, including GPS. */
    public byte[] reencode(ValidatedImage v) {
        BufferedImage src = v.image();
        BufferedImage out = src;
        if (v.format().equals("jpg")) {                       // JPEG cannot store transparency
            out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = out.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, out.getWidth(), out.getHeight());
            g.drawImage(src, 0, 0, null);
            g.dispose();
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            boolean ok = ImageIO.write(out, v.format().equals("jpg") ? "jpeg" : "png", bytes);
            if (!ok) throw bad("The photo could not be processed.");
        } catch (IOException e) {
            throw bad("The photo could not be processed.");
        }
        return bytes.toByteArray();
    }

    /** "Magic bytes": the first bytes of a real file identify its type. */
    static String detectFormat(byte[] d) {
        if (d.length >= 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "jpg";
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        if (d.length >= 8) {
            for (int i = 0; i < 8; i++) if (d[i] != png[i]) return null;
            return "png";
        }
        return null;
    }

    private static ApiException bad(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }
}