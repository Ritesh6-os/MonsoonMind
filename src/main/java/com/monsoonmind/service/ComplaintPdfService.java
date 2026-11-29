package com.monsoonmind.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.monsoonmind.domain.Incident;
import com.monsoonmind.domain.IncidentStatus;
import com.monsoonmind.domain.Role;
import com.monsoonmind.repository.IncidentRepository;
import com.monsoonmind.security.AppPrincipal;
import com.monsoonmind.web.ApiException;

/**
 * Builds a one-or-two page PDF of a filed complaint. The person who filed it, and officials/admins, may download it.
 *
 * Limit: the built-in PDF fonts only cover Western (Latin) letters, so characters from other scripts
 * (for example Kannada or Hindi) are printed as '?'. Fixing that needs an embedded Unicode font file.
 */
@Service
public class ComplaintPdfService {

    public record PdfFile(String fileName, byte[] bytes) {}

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC);

    private final IncidentRepository incidents;
    private final PhotoStorageService photos;

    public ComplaintPdfService(IncidentRepository incidents, PhotoStorageService photos) {
        this.incidents = incidents;
        this.photos = photos;
    }

    @Transactional(readOnly = true)
    public PdfFile build(long incidentId, AppPrincipal user) {
        Incident i = incidents.findById(incidentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Report not found."));
        boolean staff = user.getRole() == Role.OFFICIAL || user.getRole() == Role.ADMIN;
        boolean owner = i.getReporter() != null && i.getReporter().getId().equals(user.getId());
        if (!staff && !owner) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Report not found.");   // do not reveal that it exists
        }

        String ref = reference(i.getId());
        try (Pdf pdf = new Pdf()) {
            pdf.doc.getDocumentInformation().setTitle("MonsoonMind complaint " + ref);
            pdf.title("Waterlogging complaint");
            pdf.subtitle("Reference " + ref);

            pdf.heading("Complaint details");
            pdf.field("Filed on", WHEN.format(i.getReportedAt()));
            pdf.field("Type of problem", typeLabel(i));
            pdf.field("Water depth (estimate)", i.getDepthCm() == null ? "Not given" : i.getDepthCm() + " cm");
            pdf.field("Description", i.getDescription() == null ? "No description given" : i.getDescription());
            pdf.field("Filed by", i.getReporter() == null ? "Unknown" : i.getReporter().getName());

            pdf.heading("Location");
            pdf.field("Monitored location", i.getLocation().getName() + " (" + i.getLocation().getWard() + ")");
            pdf.field("Pin position", String.format(Locale.ROOT, "%.5f, %.5f", i.getLat(), i.getLng()));

            pdf.heading("Status");
            pdf.field("Current status", statusText(i.getStatus()));
            if (i.getDuplicateOf() != null) {
                pdf.field("Grouped with", reference(i.getDuplicateOf()) + " (same problem reported nearby)");
            }
            if (i.getVerifiedAt() != null) {
                pdf.field("Checked on", WHEN.format(i.getVerifiedAt()));
            }
            if (i.getVerifiedBy() != null) {
                pdf.field("Checked by", i.getVerifiedBy().getName());
            }

            if (i.getPhotoFile() != null) {
                pdf.heading("Photo");
                try {
                    pdf.image(photos.resolve(i.getPhotoFile()), 320, 240);
                } catch (ApiException e) {
                    pdf.paragraph("(The photo file is no longer available.)", pdf.regular, 10, Pdf.MARGIN);
                }
            }

            if (i.getImageHint() != null) {
                pdf.heading("Automatic photo hint");
                pdf.field("Hint", i.getImageHint());
                pdf.field("Water likelihood", i.getWaterLikelihood() == null
                        ? "Not available" : String.format(Locale.ROOT, "%.0f%%", i.getWaterLikelihood() * 100));
                pdf.field("Photo quality", i.getImageQualityOk() == null
                        ? "Not available" : (i.getImageQualityOk() ? "OK" : "Low"));
            }

            pdf.gap(14);
            pdf.paragraph("Generated " + WHEN.format(Instant.now()) + " by MonsoonMind, a student prototype for a fictional "
                    + "Demo City. Risk information is illustrative decision support and is not an official flood warning. "
                    + "Automatic photo hints are rough guesses and cannot measure water depth. Filing a complaint does not "
                    + "guarantee that any action will be taken.", pdf.regular, 8.5f, Pdf.MARGIN);

            return new PdfFile("complaint-" + ref + ".pdf", pdf.toBytes());
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The PDF could not be created.");
        }
    }

    private static String reference(Long id) {
        return String.format("MM-%06d", id);
    }

    private static String typeLabel(Incident i) {
        return switch (i.getType()) {
            case BLOCKAGE -> "Blocked drain";
            case FLOODING -> "Flooding";
            case STANDING_WATER -> "Standing water";
        };
    }

    private static String statusText(IncidentStatus s) {
        return switch (s) {
            case PENDING -> "Pending: waiting for an official to check it";
            case VERIFIED -> "Verified by an official";
            case REJECTED -> "Not accepted by an official";
        };
    }

    /** Keeps only characters the standard PDF fonts can print. Everything else becomes '?'. */
    static String clean(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '\n' || c == '\r' || c == '\t' || c == 160) b.append(' ');
            else if ((c >= 32 && c <= 126) || (c >= 161 && c <= 255 && c != 173)) b.append(c);
            else b.append('?');
        }
        return b.toString();
    }

    /** A tiny helper that writes lines top to bottom, wraps long text and starts a new page when needed. */
    private static final class Pdf implements AutoCloseable {
        static final float MARGIN = 50f;
        static final float WIDTH = PDRectangle.A4.getWidth();
        static final float HEIGHT = PDRectangle.A4.getHeight();
        static final float LABEL_W = 135f;

        final PDDocument doc = new PDDocument();
        final PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        final PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDPageContentStream cs;
        float y;

        Pdf() throws IOException {
            newPage();
        }

        void newPage() throws IOException {
            closeStream();
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            cs = new PDPageContentStream(doc, page);
            y = HEIGHT - MARGIN;
        }

        void ensure(float needed) throws IOException {
            if (y - needed < MARGIN) newPage();
        }

        void gap(float h) {
            y -= h;
        }

        private void draw(PDType1Font font, float size, float x, String text) throws IOException {
            cs.beginText();
            cs.setFont(font, size);
            cs.newLineAtOffset(x, y);
            cs.showText(text);
            cs.endText();
        }

        void title(String text) throws IOException {
            ensure(40);
            y -= 24;
            cs.setNonStrokingColor(0.043f, 0.267f, 0.341f);
            draw(bold, 22, MARGIN, clean(text));
            cs.setNonStrokingColor(0f, 0f, 0f);
        }

        void subtitle(String text) throws IOException {
            ensure(24);
            y -= 18;
            draw(regular, 12, MARGIN, clean(text));
        }

        void heading(String text) throws IOException {
            ensure(40);
            y -= 26;
            draw(bold, 13, MARGIN, clean(text));
            cs.setStrokingColor(0.78f, 0.85f, 0.88f);
            cs.setLineWidth(0.8f);
            cs.moveTo(MARGIN, y - 4);
            cs.lineTo(WIDTH - MARGIN, y - 4);
            cs.stroke();
            y -= 8;
        }

        /** "Label: value" with the value wrapped in its own column. */
        void field(String label, String value) throws IOException {
            float size = 10.5f, leading = size * 1.35f;
            List<String> lines = wrap(clean(value), regular, size, WIDTH - MARGIN - (MARGIN + LABEL_W));
            ensure(leading);
            y -= leading;
            draw(bold, size, MARGIN, clean(label));
            boolean first = true;
            for (String l : lines) {
                if (!first) {
                    ensure(leading);
                    y -= leading;
                }
                draw(regular, size, MARGIN + LABEL_W, l);
                first = false;
            }
            y -= 2;
        }

        void paragraph(String text, PDType1Font font, float size, float x) throws IOException {
            float leading = size * 1.35f;
            for (String l : wrap(clean(text), font, size, WIDTH - MARGIN - x)) {
                ensure(leading);
                y -= leading;
                draw(font, size, x, l);
            }
        }

        void image(Path file, float maxW, float maxH) throws IOException {
            try {
                PDImageXObject img = PDImageXObject.createFromFile(file.toString(), doc);
                float scale = Math.min(1f, Math.min(maxW / img.getWidth(), maxH / img.getHeight()));
                float w = img.getWidth() * scale, h = img.getHeight() * scale;
                ensure(h + 8);
                y -= h;
                cs.drawImage(img, MARGIN, y, w, h);
                y -= 8;
            } catch (IOException | RuntimeException e) {
                paragraph("(The photo could not be placed in this PDF.)", regular, 10, MARGIN);
            }
        }

        private static List<String> wrap(String text, PDType1Font font, float size, float maxWidth) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder cur = new StringBuilder();
            for (String raw : text.trim().split("\\s+")) {
                String word = raw;
                if (word.isEmpty()) continue;
                while (width(font, word, size) > maxWidth && word.length() > 1) {   // a very long word: cut it
                    int cut = word.length() - 1;
                    while (cut > 1 && width(font, word.substring(0, cut), size) > maxWidth) cut--;
                    if (cur.length() > 0) {
                        lines.add(cur.toString());
                        cur.setLength(0);
                    }
                    lines.add(word.substring(0, cut));
                    word = word.substring(cut);
                }
                if (word.isEmpty()) continue;
                String candidate = cur.length() == 0 ? word : cur + " " + word;
                if (width(font, candidate, size) > maxWidth && cur.length() > 0) {
                    lines.add(cur.toString());
                    cur = new StringBuilder(word);
                } else {
                    cur = new StringBuilder(candidate);
                }
            }
            if (cur.length() > 0) lines.add(cur.toString());
            return lines;
        }

        private static float width(PDType1Font font, String s, float size) throws IOException {
            return font.getStringWidth(s) / 1000f * size;
        }

        private void closeStream() throws IOException {
            if (cs != null) {
                cs.close();
                cs = null;
            }
        }

        byte[] toBytes() throws IOException {
            closeStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }

        @Override
        public void close() throws IOException {
            closeStream();
            doc.close();
        }
    }
}