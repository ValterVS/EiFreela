package br.dev.valtersilva.eifreela.intelligence;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
class AiConfiguration {
    private final Environment env;

    AiConfiguration(Environment env) { this.env = env; }

    String key() { return value("OPENAI_API_KEY"); }
    String model(String operation) { return value(operation.equals("EXTRACTION") ? "OPENAI_EXTRACTION_MODEL" : "OPENAI_ANALYSIS_MODEL"); }
    int operationLimit() { return number("EIFREELA_AI_OPERATION_TOKENS", 24_000, 1, 150_000); }
    int dailyLimit() { return number("EIFREELA_AI_DAILY_TOKENS", 100_000, 1, 100_000_000); }
    int monthlyLimit() { return number("EIFREELA_AI_MONTHLY_TOKENS", 500_000, 1, 100_000_000); }
    int outputLimit() { return number("EIFREELA_AI_MAX_OUTPUT_TOKENS", 2400, 256, 8192); }
    Duration timeout() { return Duration.ofSeconds(number("EIFREELA_AI_TIMEOUT_SECONDS", 25, 1, 90)); }

    BigDecimal price(String operation, boolean input) {
        String prefix = operation.equals("EXTRACTION") ? "OPENAI_EXTRACTION_" : "OPENAI_ANALYSIS_";
        String rate = value(prefix + (input ? "INPUT_USD_PER_MILLION" : "OUTPUT_USD_PER_MILLION"));
        if (rate.isEmpty()) return null;
        BigDecimal result = new BigDecimal(rate);
        if (result.signum() < 0 || result.compareTo(BigDecimal.valueOf(1_000_000)) > 0) {
            throw new IllegalArgumentException("Invalid AI price");
        }
        return result;
    }

    private int number(String name, int fallback, int min, int max) {
        String raw = value(name);
        int number = raw.isEmpty() ? fallback : Integer.parseInt(raw);
        if (number < min || number > max) throw new IllegalArgumentException("Invalid AI limit");
        return number;
    }

    private String value(String name) {
        return env.getProperty(name, "").strip();
    }
}
