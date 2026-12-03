package com.example.aicompanion.ai;

import com.google.gson.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class GeminiClient {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** history: чередующиеся пары {role, text}, role = "user" | "model" */
    public static CompletableFuture<String> ask(String systemPrompt, List<String[]> history) {
        CompanionConfig cfg = CompanionConfig.get();
        if (cfg.apiKey == null || cfg.apiKey.isBlank()) {
            return CompletableFuture.completedFuture("(API-ключ не задан: /companion key <ключ>)");
        }

        JsonObject body = new JsonObject();
        JsonObject sys = new JsonObject();
        JsonArray sysParts = new JsonArray();
        JsonObject sysText = new JsonObject();
        sysText.addProperty("text", systemPrompt);
        sysParts.add(sysText);
        sys.add("parts", sysParts);
        body.add("systemInstruction", sys);

        JsonArray contents = new JsonArray();
        for (String[] m : history) {
            JsonObject c = new JsonObject();
            c.addProperty("role", m[0]);
            JsonArray parts = new JsonArray();
            JsonObject p = new JsonObject();
            p.addProperty("text", m[1]);
            parts.add(p);
            c.add("parts", parts);
            contents.add(c);
        }
        body.add("contents", contents);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + cfg.model + ":generateContent"))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", cfg.apiKey.trim())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(resp -> {
            if (resp.statusCode() != 200) {
                return "(ошибка Gemini " + resp.statusCode() + ")";
            }
            try {
                JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
                return json.getAsJsonArray("candidates").get(0).getAsJsonObject()
                        .getAsJsonObject("content").getAsJsonArray("parts").get(0)
                        .getAsJsonObject().get("text").getAsString().trim();
            } catch (Exception e) {
                return "(не смог разобрать ответ)";
            }
        }).exceptionally(e -> "(нет связи с Gemini)");
    }
}
