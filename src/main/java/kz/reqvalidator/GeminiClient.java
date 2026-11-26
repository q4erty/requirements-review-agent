package kz.reqvalidator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Минимальный клиент Gemini REST API (generateContent) с режимом JSON и повторами при 429/5xx. */
public final class GeminiClient {
    private static final int MAX_ATTEMPTS = 6;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();
    private final Config config;

    public GeminiClient(Config config) {
        this.config = config;
    }

    public String generateJson(String system, String user) throws IOException, InterruptedException {
        ObjectNode body = Json.MAPPER.createObjectNode();
        body.putObject("systemInstruction").putArray("parts").addObject().put("text", system);
        ObjectNode content = body.putArray("contents").addObject();
        content.put("role", "user");
        content.putArray("parts").addObject().put("text", user);
        ObjectNode gen = body.putObject("generationConfig");
        gen.put("temperature", 0);
        gen.put("responseMimeType", "application/json");

        String payload = Json.MAPPER.writeValueAsString(body);
        URI uri = URI.create("https://generativelanguage.googleapis.com/v1beta/models/"
                + config.model() + ":generateContent");

        long backoffMs = 4000;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(240))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", config.apiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = http.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();

            if (status == 200) {
                JsonNode root = Json.MAPPER.readTree(response.body());
                JsonNode text = root.at("/candidates/0/content/parts/0/text");
                if (text.isMissingNode() || text.asText().isBlank()) {
                    throw new IOException("Пустой ответ модели: " + response.body());
                }
                return stripFences(text.asText());
            }
            if (status == 429 || status >= 500) {
                System.err.printf("Gemini вернул %d, повтор %d/%d через %d с%n",
                        status, attempt, MAX_ATTEMPTS, backoffMs / 1000);
                Thread.sleep(backoffMs);
                backoffMs = Math.min(backoffMs * 2, 60_000);
                continue;
            }
            throw new IOException("Ошибка Gemini API " + status + ": " + response.body());
        }
        throw new IOException("Gemini API недоступен: исчерпаны повторы");
    }

    private static String stripFences(String s) {
        String t = s.strip();
        if (t.startsWith("```")) {
            int firstNl = t.indexOf('\n');
            int lastFence = t.lastIndexOf("```");
            if (firstNl > 0 && lastFence > firstNl) {
                t = t.substring(firstNl + 1, lastFence).strip();
            }
        }
        return t;
    }
}
