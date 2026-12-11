package br.dev.valtersilva.eifreela.commercial;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
class TelegramBotApi implements TelegramTransport {
    private final Environment environment;
    private final CommercialData json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
        .followRedirects(HttpClient.Redirect.NEVER).build();

    TelegramBotApi(Environment environment,CommercialData json) { this.environment=environment; this.json=json; }

    private String token() { return environment.getProperty("TELEGRAM_BOT_TOKEN","").strip(); }
    public String chat() { return environment.getProperty("TELEGRAM_CHAT_ID","").strip(); }

    public boolean configured() {
        return environment.getProperty("EIFREELA_TELEGRAM_ENABLED",Boolean.class,false)
            && token().matches("[0-9]{1,20}:[A-Za-z0-9_-]{12,100}") && chat().matches("-?[1-9][0-9]{0,18}");
    }

    public Outcome send(String destination,String text) {
        if (!configured() || !chat().equals(destination)) return Outcome.UNAUTHORIZED;
        try {
            var request=HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot"+token()+"/sendMessage"))
                .timeout(Duration.ofSeconds(9)).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.json(Map.of("chat_id",destination,"text",text,
                    "link_preview_options",Map.of("is_disabled",true))))).build();
            var response=http.send(request,HttpResponse.BodyHandlers.ofString());
            // A definite rejection can be retried. A lost response could already have delivered the message.
            if (response.statusCode()==401 || response.statusCode()==403) return Outcome.UNAUTHORIZED;
            JsonNode body=json.tree(response.body());
            if (body.path("ok").asBoolean(false) && response.statusCode()==200) {
                return destination.equals(body.path("result").path("chat").path("id").asText()) ? Outcome.SENT : Outcome.UNCERTAIN;
            }
            if (body.has("ok") && body.path("ok").isBoolean() && !body.path("ok").asBoolean()
                && (response.statusCode()==429 || response.statusCode()>=500)) return Outcome.RETRY;
            return response.statusCode()>=500 ? Outcome.UNCERTAIN : Outcome.FAILED;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Outcome.UNCERTAIN;
        } catch (java.io.IOException | RuntimeException ex) {
            return Outcome.UNCERTAIN;
        }
    }
}
