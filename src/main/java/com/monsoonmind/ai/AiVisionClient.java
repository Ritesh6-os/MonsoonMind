package com.monsoonmind.ai;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;

import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Talks to any "OpenAI-compatible" chat service (Groq, OpenRouter, Ollama, Mistral...).
 * Settings come from environment variables, never from code:
 *   AI_API_KEY   the key (required; for Ollama any text such as "local")
 *   AI_BASE_URL  default https://api.groq.com/openai/v1
 *   AI_MODEL     default qwen/qwen3.6-27b (must be a model that accepts images)
 *
 * generateJson sends a prompt (and optionally one photo) and returns the reply parsed as JSON.
 * The reply is untrusted text: callers must validate every field.
 */
@Component
public class AiVisionClient {

    private static final Logger log = LoggerFactory.getLogger(AiVisionClient.class);
    private static final int MAX_SIDE_PX = 1024;

    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final ObjectMapper mapper;
    private final HttpClient http;

    public AiVisionClient(ObjectMapper mapper,
                          @Value("${AI_API_KEY:}") String apiKey,
                          @Value("${AI_BASE_URL:https://api.groq.com/openai/v1}") String baseUrl,
                          @Value("${AI_MODEL:qwen/qwen3.6-27b}") String model) {
        this.mapper = mapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        String b = (baseUrl == null || baseUrl.isBlank()) ? "https://api.groq.com/openai/v1" : baseUrl.trim();
        this.baseUrl = b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
        this.model = (model == null || model.isBlank()) ? "qwen/qwen3.6-27b" : model.trim();
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
        if (enabled()) {
            log.info("AI vision is on (model {} at {}).", this.model, this.baseUrl);
        } else {
            log.info("AI vision is off (AI_API_KEY is not set).");
        }
    }

    public boolean enabled() {
        return !apiKey.isEmpty();
    }

    public String model() {
        return model;
    }

    /** Sends the prompt (and the photo, if given) and returns the model's reply parsed as a JSON object. */
    public JsonNode generateJson(String prompt, Path image) throws IOException, InterruptedException {
        ArrayNode content = mapper.createArrayNode();
        ObjectNode textPart = content.addObject();
        textPart.put("type", "text");
        textPart.put("text", prompt);
        if (image != null) {
            ObjectNode imagePart = content.addObject();
            imagePart.put("type", "image_url");
            imagePart.putObject("image_url").put("url", imageDataUrl(image));
        }

        ObjectNode body = mapper.createObjectNode();
        body.put("model", model);
        body.put("temperature", 0.2);
        body.put("max_tokens", 1500);
        ObjectNode message = body.putArray("messages").addObject();
        message.put("role", "user");
        message.set("content", content);

        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                .timeout(Duration.ofSeconds(90))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("AI service returned HTTP " + response.statusCode() + ": " + shorten(response.body(), 300));
        }

        JsonNode root = mapper.readTree(response.body());
        JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
        String text;
        if (contentNode.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode part : contentNode) sb.append(part.path("text").asText(""));
            text = sb.toString();
        } else {
            text = contentNode.asText("");
        }
        if (text.isBlank()) {
            throw new IOException("AI service returned no text.");
        }
        return extractJson(text);
    }

    /* ------------------------------------------------------------------ helpers */

    /** Pulls the JSON object out of the reply, ignoring any thinking text or code fences around it. */
    private JsonNode extractJson(String text) throws IOException {
        String t = text.replaceAll("(?s)<think>.*?</think>", "").trim();
        int start = t.indexOf('{');
        int end = t.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IOException("AI reply was not JSON.");
        }
        JsonNode node;
        try {
            node = mapper.readTree(t.substring(start, end + 1));
        } catch (IOException e) {
            throw new IOException("AI reply could not be read as JSON.");
        }
        if (node == null || !node.isObject()) {
            throw new IOException("AI reply was not a JSON object.");
        }
        return node;
    }

    /** Shrinks the stored photo (longest side 1024 px) and returns it as a data URL, to keep requests small. */
    private String imageDataUrl(Path path) throws IOException {
        byte[] raw = Files.readAllBytes(path);
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(raw));
            if (src != null) {
                int w = src.getWidth();
                int h = src.getHeight();
                double scale = Math.min(1.0, (double) MAX_SIDE_PX / Math.max(w, h));
                int nw = Math.max(1, (int) Math.round(w * scale));
                int nh = Math.max(1, (int) Math.round(h * scale));
                BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = out.createGraphics();
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, nw, nh);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(src, 0, 0, nw, nh, null);
                g.dispose();
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                if (ImageIO.write(out, "jpg", bos)) {
                    return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bos.toByteArray());
                }
            }
        } catch (Exception e) {
            log.debug("Photo could not be resized, sending the original: {}", e.getMessage());
        }
        String name = path.getFileName().toString().toLowerCase();
        String mime = name.endsWith(".png") ? "image/png" : name.endsWith(".webp") ? "image/webp" : "image/jpeg";
        return "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(raw);
    }

    private static String shorten(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > max ? t.substring(0, max) + "..." : t;
    }
}