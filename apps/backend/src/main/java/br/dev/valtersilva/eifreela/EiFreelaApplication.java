package br.dev.valtersilva.eifreela;

import com.fasterxml.jackson.core.StreamReadConstraints;
import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jackson2.autoconfigure.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class EiFreelaApplication {
    public static void main(String[] args) {
        SpringApplication.run(EiFreelaApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    Jackson2ObjectMapperBuilderCustomizer jsonLimits() {
        return builder -> builder.postConfigurer(mapper -> mapper.getFactory().setStreamReadConstraints(
            StreamReadConstraints.builder()
                .maxStringLength(12_000)
                .maxDocumentLength(80_000)
                .maxNestingDepth(12)
                .build()
        ));
    }
}
