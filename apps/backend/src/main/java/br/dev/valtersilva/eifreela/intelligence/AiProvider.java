package br.dev.valtersilva.eifreela.intelligence;

import com.fasterxml.jackson.databind.JsonNode;

interface AiProvider {
    boolean available();
    Result respond(Request request);

    record Request(String model, String schemaName, String instructions, String input, JsonNode schema, int maxOutputTokens) {}
    record Result(JsonNode document, Integer inputTokens, Integer outputTokens) {}
}
