package br.dev.valtersilva.eifreela.source;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sources")
public class SourceController {
    private final SourceRepository sources;

    SourceController(SourceRepository sources) {
        this.sources = sources;
    }

    @GetMapping
    List<Source.View> list() {
        return sources.findAllByOrderByCode().stream().map(Source::view).toList();
    }
}
