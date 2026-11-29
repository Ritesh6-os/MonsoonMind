package com.monsoonmind.ai;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Small wrapper around Google's Gemini generateContent endpoint.
 * - The API key comes from GEMINI_API_KEY (mm.gemini.api-key). It is never logged or sent to the browser.
 * - Asks for JSON only and returns it parsed. Callers must treat the content as untrusted.
 */
@Component
public class GeminiClient {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/";

    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String apiKey;
    private final String model;
    private final int timeoutSeconds;

    public GeminiClient(ObjectMapper mapper,
                        @Value("${mm.gemini.api-key:}") String apiKey,
                        @Value("${mm.gemini.model:gemini-3.5-flash}") String model,
                        @Value("${mm.gemini.timeout-seconds:25}") int timeoutSeconds) {
        this.mapper = mapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.timeoutSeconds = Math.max(timeoutSeconds, 25);
    }

    public boolean enabled() {
        return !apiKey.isEmpty();
    }

    public String model() {
        return model;
    }

    /** Sends the prompt (and the photo, if given) and returns the JSON object the model answered with. */
    public JsonNode generateJson(String prompt, Path image) throws IOException, InterruptedException {
        ObjectNode root = mapper.createObjectNode();
        ArrayNode parts = root.putArray("contents").addObject().putArray("parts");
        if (image != null) {
            String name = image.getFileName().toString().toLowerCase();
            String mime = name.endsWith(".png") ? "image/png" : "image/jpeg";
            ObjectNode inline = parts.addObject().putObject("inline_data");
            inline.put("mime_type", mime);
            inline.put("data", Base64.getEncoder().encodeToString(Files.readAllBytes(image)));
        }
        parts.addObject().put("text", prompt);
        ObjectNode gen = root.putObject("generationConfig");
        gen.put("temperature", 0);
        gen.put("responseMimeType", "application/json");

        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE_URL + model + ":generateContent"))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(root)))
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Google returned HTTP " + response.statusCode() + ": " + shortError(response.body()));
        }

        String text = "";
        for (JsonNode part : mapper.readTree(response.body()).path("candidates").path(0).path("content").path("parts")) {
            String t = part.path("text").asText("");
            if (!t.isBlank()) text = t;
        }
        if (text.isBlank()) throw new IOException("Google returned no text (the content may have been blocked).");
        JsonNode out = mapper.readTree(stripFences(text));
        if (!out.isObject()) throw new IOException("Google did not return a JSON object.");
        return out;
    }

    private String shortError(String body) {
        try {
            String msg = mapper.readTree(body).path("error").path("message").asText("");
            if (!msg.isBlank()) return msg.length() > 200 ? msg.substring(0, 200) : msg;
        } catch (IOException ignored) {
            // not JSON
        }
        return body == null ? "" : body.substring(0, Math.min(body.length(), 120));
    }

    private static String stripFences(String text) {
        String t = text.trim();
        if (t.startsWith("```")) {
            t = t.replaceFirst("^```[a-zA-Z]*", "");
            int end = t.lastIndexOf("```");
            if (end >= 0) t = t.substring(0, end);
        }
        return t.trim();
    }
}