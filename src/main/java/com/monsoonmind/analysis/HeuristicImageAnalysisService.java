package com.monsoonmind.analysis;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import com.monsoonmind.domain.ImageAnalysisResult;
import com.monsoonmind.service.ImageAnalysisService;

/**
 * A ROUGH, TRANSPARENT HINT. This is not machine learning and it never verifies anything.
 *
 * Quality checks: very small image, very dark, overexposed, blurry (low Laplacian variance).
 * Water hint: the share of pixels in the LOWER HALF of the photo whose colour looks like
 *   (a) grey / low-saturation reflective surfaces, (b) muddy brown, or (c) pale sky-blue reflections.
 *
 * Limits: wet or plain concrete roads are also grey, so false positives are common. Dry brown soil
 * can look like muddy water. It cannot measure depth. The thresholds below are starting values that
 * should be tuned with real photos. A human official verifies every report.
 *
 * Switch it off with mm.image-analysis=stub in application.properties.
 */
@Service
@Primary
@ConditionalOnProperty(name = "mm.image-analysis", havingValue = "heuristic", matchIfMissing = true)
public class HeuristicImageAnalysisService implements ImageAnalysisService {

    static final int MIN_SIDE_PX = 200;
    static final int ANALYSIS_SIDE_PX = 256;     // photos are shrunk to this size before measuring
    static final double DARK_MEAN = 45;          // average brightness (0-255) below this = too dark
    static final double BRIGHT_MEAN = 235;       // above this = overexposed
    static final double BLUR_VARIANCE = 60;      // Laplacian variance below this = blurry

    @Override
    public ImageAnalysisResult analyze(Path photo) {
        BufferedImage original;
        try {
            original = ImageIO.read(photo.toFile());
        } catch (IOException e) {
            original = null;
        }
        if (original == null) {
            return new ImageAnalysisResult(false, List.of("The photo could not be read."), null,
                    "Automated hint: the photo could not be analysed. An official will still review your report.");
        }

        List<String> flags = new ArrayList<>();
        if (original.getWidth() < MIN_SIDE_PX || original.getHeight() < MIN_SIDE_PX) {
            flags.add("Photo is very small (under 200 pixels), so details are hard to see.");
        }

        BufferedImage img = shrink(original);
        int w = img.getWidth(), h = img.getHeight();
        double[][] gray = new double[h][w];
        double sum = 0;
        int lowerPixels = 0, waterLike = 0;
        float[] hsb = new float[3];

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                double lum = 0.299 * r + 0.587 * g + 0.114 * b;
                gray[y][x] = lum;
                sum += lum;
                if (y >= h / 2) {                       // lower half of the frame
                    lowerPixels++;
                    Color.RGBtoHSB(r, g, b, hsb);
                    if (isWaterLike(hsb)) waterLike++;
                }
            }
        }

        double mean = sum / (w * h);
        if (mean < DARK_MEAN) flags.add("Photo is very dark, so details may be hard to see.");
        if (mean > BRIGHT_MEAN) flags.add("Photo is overexposed (very bright), so details may be hard to see.");
        if (laplacianVariance(gray) < BLUR_VARIANCE) flags.add("Photo looks blurry or has very little detail.");

        double share = lowerPixels == 0 ? 0 : (double) waterLike / lowerPixels;
        double likelihood = Math.round(Math.max(0, Math.min(1, share)) * 100) / 100.0;
        boolean qualityOk = flags.isEmpty();
        return new ImageAnalysisResult(qualityOk, flags, likelihood, hint(likelihood, qualityOk));
    }

    private static boolean isWaterLike(float[] hsb) {
        float hue = hsb[0] * 360f, s = hsb[1], v = hsb[2];
        boolean greyReflective = s < 0.20f && v > 0.35f && v < 0.92f;
        boolean muddyBrown = hue >= 15 && hue <= 50 && s >= 0.15f && s <= 0.55f && v >= 0.25f && v <= 0.70f;
        boolean skyReflection = hue >= 180 && hue <= 250 && s < 0.45f && v >= 0.30f;
        return greyReflective || muddyBrown || skyReflection;
    }

    /** Variance of the Laplacian: a standard sharpness measure. Higher = more edges = sharper. */
    private static double laplacianVariance(double[][] g) {
        int h = g.length, w = g[0].length;
        if (h < 3 || w < 3) return 0;
        double sum = 0, sumSq = 0;
        int n = 0;
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                double lap = g[y - 1][x] + g[y + 1][x] + g[y][x - 1] + g[y][x + 1] - 4 * g[y][x];
                sum += lap;
                sumSq += lap * lap;
                n++;
            }
        }
        double mean = sum / n;
        return sumSq / n - mean * mean;
    }

    private static BufferedImage shrink(BufferedImage src) {
        int w = src.getWidth(), h = src.getHeight();
        double scale = Math.min(1.0, (double) ANALYSIS_SIDE_PX / Math.max(w, h));
        int nw = Math.max(1, (int) Math.round(w * scale));
        int nh = Math.max(1, (int) Math.round(h * scale));
        BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        return out;
    }

    private static String hint(double likelihood, boolean qualityOk) {
        String main;
        if (likelihood >= 0.6) main = "Large grey or brown reflective areas in the lower half of the photo could be standing water.";
        else if (likelihood >= 0.3) main = "Some areas in the lower half of the photo might be water.";
        else main = "No obvious water-like colours found in the lower half of the photo (this does not rule out flooding).";
        String quality = qualityOk ? "" : " Photo quality is low, so this hint is less reliable.";
        return "Automated hint (rough guess): " + main + quality
                + " It cannot measure depth, and an official will verify your report.";
    }
}