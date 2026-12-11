package br.dev.valtersilva.eifreela.intelligence;

import static br.dev.valtersilva.eifreela.intelligence.IntelligenceSettings.invalidOutput;
import static br.dev.valtersilva.eifreela.intelligence.IntelligenceSettings.problem;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class OpenAiResponses implements AiProvider {
    private static final URI ENDPOINT = URI.create("https://api.openai.com/v1/responses");
    private final AiConfiguration config;
    private final IntelligenceSettings json;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    OpenAiResponses(AiConfiguration config, IntelligenceSettings json) {
        this.config = config;
        this.json = json;
    }

    @Override
    public boolean available() { return !config.key().isEmpty(); }

    static Map<String, Object> body(Request request) {
        return Map.of("model", request.model(), "instructions", request.instructions(), "input", request.input(),
            "store", false, "max_output_tokens", request.maxOutputTokens(),
            "text", Map.of("format", Map.of("type", "json_schema", "name", request.schemaName(), "strict", true,
                "schema", request.schema())));
    }

    @Override
    public Result respond(Request request) {
        var message = HttpRequest.newBuilder(ENDPOINT).timeout(config.timeout())
            .header("Authorization", "Bearer " + config.key()).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json.write(body(request)))).build();
        var task = http.sendAsync(message, HttpResponse.BodyHandlers.ofInputStream());
        try {
            var response = task.get(config.timeout().toMillis(), TimeUnit.MILLISECONDS);
            try (var stream = response.body()) {
                if (response.statusCode() == 429) {
                    throw problem(HttpStatus.TOO_MANY_REQUESTS, "provider_rate_limit", "O provedor limitou as chamadas. Tente mais tarde.");
                }
                if (response.statusCode() != 200) throw unavailable();
                // Closing the response stream on timeout also cancels the remaining download.
                var read = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                    try { return stream.readNBytes(160_001); }
                    catch (IOException ex) { throw unavailable(); }
                });
                byte[] payload = read.get(config.timeout().toMillis(), TimeUnit.MILLISECONDS);
                if (payload.length > 160_000) throw invalidOutput();
                return decode(json.tree(new String(payload, java.nio.charset.StandardCharsets.UTF_8)), json);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            task.cancel(true);
            throw unavailable();
        } catch (ExecutionException | TimeoutException | IOException ex) {
            task.cancel(true);
            throw unavailable();
        } catch (IllegalStateException ex) {
            throw invalidOutput();
        }
    }

    static Result decode(JsonNode envelope, IntelligenceSettings json) {
        if (envelope == null || !envelope.path("status").asText().equals("completed")) throw invalidOutput();
        JsonNode parsed = null;
        for (JsonNode entry : envelope.path("output")) {
            if (!entry.path("type").asText().equals("message")) continue;
            for (JsonNode content : entry.path("content")) {
                String type = content.path("type").asText();
                if (type.equals("refusal")) throw invalidOutput();
                if (type.equals("output_text")) {
                    if (parsed != null || !content.path("text").isTextual()) throw invalidOutput();
                    parsed = json.tree(content.path("text").asText());
                }
            }
        }
        if (parsed == null || !parsed.isObject()) throw invalidOutput();
        return new Result(parsed, tokens(envelope.path("usage").path("input_tokens")), tokens(envelope.path("usage").path("output_tokens")));
    }

    private static Integer tokens(JsonNode value) {
        return value.isIntegralNumber() && value.canConvertToInt() && value.asInt() >= 0 ? value.asInt() : null;
    }

    private static RuntimeException unavailable() {
        return problem(HttpStatus.BAD_GATEWAY, "provider_unavailable", "A API de IA está indisponível. Verifique a configuração ou tente mais tarde.");
    }
}
