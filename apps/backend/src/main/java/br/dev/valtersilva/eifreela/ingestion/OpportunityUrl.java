package br.dev.valtersilva.eifreela.ingestion;

import br.dev.valtersilva.eifreela.shared.ApiException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;

final class OpportunityUrl {
    private static final Set<String> TRACKING = Set.of(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id", "gclid", "fbclid"
    );

    private OpportunityUrl() {}

    static String normalize(String input, String baseUrl) {
        URI uri;
        try {
            uri = URI.create(input).parseServerAuthority();
        } catch (IllegalArgumentException | java.net.URISyntaxException ex) {
            throw invalidUrl();
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || uri.getRawUserInfo() != null ||
            !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")) ||
            (uri.getPort() != -1 && (uri.getPort() < 1 || uri.getPort() > 65535))) {
            throw invalidUrl();
        }

        scheme = scheme.toLowerCase(Locale.ROOT);
        host = host.toLowerCase(Locale.ROOT);
        if (baseUrl != null) {
            String expected = URI.create(baseUrl).getHost();
            if (!host.equals(expected) && !host.equals(expected.replaceFirst("^www\\.", ""))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "source_url_mismatch", "O domínio do link não corresponde à plataforma.");
            }
        }

        int port = uri.getPort();
        boolean defaultPort = port == -1 || (scheme.equals("https") && port == 443) || (scheme.equals("http") && port == 80);
        String path = uri.getRawPath();
        String query = uri.getRawQuery();
        String keptQuery = query == null ? "" : Arrays.stream(query.split("&", -1))
            .filter(pair -> !TRACKING.contains(pair.split("=", 2)[0]))
            .collect(Collectors.joining("&"));

        String fragment = uri.getRawFragment();
        String route = fragment != null && (fragment.startsWith("/") || fragment.startsWith("!/")) ? "#" + fragment : "";
        String normalized = scheme + "://" + host + (defaultPort ? "" : ":" + port)
            + (path.isEmpty() ? "/" : path) + (keptQuery.isEmpty() ? "" : "?" + keptQuery) + route;
        // Leave room for the source key in PostgreSQL's unique B-tree index.
        if (normalized.length() > 1500 || normalized.getBytes(StandardCharsets.UTF_8).length > 2000) {
            throw invalidUrl();
        }
        return normalized;
    }

    private static ApiException invalidUrl() {
        return new ApiException(HttpStatus.BAD_REQUEST, "invalid_url", "Informe um link HTTP ou HTTPS válido, sem credenciais.");
    }
}
