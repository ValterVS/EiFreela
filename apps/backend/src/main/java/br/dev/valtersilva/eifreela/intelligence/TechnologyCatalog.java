package br.dev.valtersilva.eifreela.intelligence;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class TechnologyCatalog {
    private static final List<String> NAMES = List.of("Java", "Spring Boot", "Python", "JavaScript", "TypeScript",
        "React", "React Native", "Next.js", "PostgreSQL", "Docker", "Git", "GitHub", "API REST", "Shopify",
        "AutoDS", "Node.js", "Angular", "Vue", "PHP", "WordPress", "AWS", "MySQL", "Kotlin", "Flutter", "C#", ".NET",
        "n8n", "WhatsApp Business Platform", "WhatsApp Cloud API", "RAG", "Agentes de IA", "OpenAI API", "Webhooks",
        "Supabase", "Firebase", "WooCommerce", "Integrações CRM", "Google Calendar", "Cal.com", "Stripe", "Make", "Zapier");
    private static final Map<String, String> ALIASES = Map.ofEntries(
        Map.entry("postgres", "postgresql"), Map.entry("nextjs", "next.js"), Map.entry("next js", "next.js"),
        Map.entry("nodejs", "node.js"), Map.entry("node js", "node.js"), Map.entry("js", "javascript"),
        Map.entry("ts", "typescript"), Map.entry("apis rest", "api rest"), Map.entry("rest api", "api rest"),
        Map.entry("reactjs", "react"), Map.entry("react.js", "react"), Map.entry("springboot", "spring boot"),
        Map.entry("whatsapp business cloud api", "whatsapp cloud api"), Map.entry("cloud api do whatsapp", "whatsapp cloud api"),
        Map.entry("retrieval-augmented generation", "rag"), Map.entry("retrieval augmented generation", "rag"),
        Map.entry("ai agents", "agentes de ia"), Map.entry("agente de ia", "agentes de ia"), Map.entry("ai agent", "agentes de ia"),
        Map.entry("api da openai", "openai api"), Map.entry("webhook", "webhooks"),
        Map.entry("integracao crm", "integracoes crm"), Map.entry("integracao com crm", "integracoes crm"),
        Map.entry("integracoes com crm", "integracoes crm"), Map.entry("crm integration", "integracoes crm"),
        Map.entry("crm integrations", "integracoes crm"), Map.entry("google agenda", "google calendar"),
        Map.entry("make.com", "make"));
    static final Pattern REQUIRED = Pattern.compile("(?im)^[ \\t]*(?:requisito(?:s)? obrigat[oó]rio(?:s)?|obrigat[oó]rio(?:s)?|mandatory|required)[ \\t]*:[ \\t]*([^\\r\\n]+)");
    private static final String BOUNDARY = "[\\p{L}\\p{N}_]";
    private static final Map<String, Pattern> PATTERNS = NAMES.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
        TechnologyCatalog::key, name -> pattern(key(name))));

    private TechnologyCatalog() {}

    public static List<String> requirements(String text) {
        var required=new java.util.LinkedHashSet<String>();
        var matcher=REQUIRED.matcher(text);
        while (matcher.find()) for (String item:matcher.group(1).split("\\s*[;,]\\s*")) {
            if (!item.isBlank() && item.length()<=240) required.add(item.strip());
        }
        return List.copyOf(required);
    }

    public static List<String> observed(String text) {
        var result = new ArrayList<String>();
        String normalized = clean(text);
        for (String name : NAMES) if (matches(text, normalized, key(name))) result.add(name);
        return List.copyOf(result);
    }

    public static Map<String, String> identified(String text, Iterable<String> additions) {
        var result = new LinkedHashMap<String, String>();
        observed(text).forEach(name -> result.put(key(name), name));
        for (String name : additions) if (mentions(text, name)) result.putIfAbsent(key(name), name);
        return result;
    }

    public static boolean mentions(String text, String name) {
        return text != null && name != null && !name.isBlank() && matches(text, clean(text), key(name));
    }

    private static boolean matches(String raw, String normalized, String key) {
        if (key.equals("rag") && Pattern.compile("(?<!"+BOUNDARY+")RAG(?!"+BOUNDARY+")").matcher(raw).find()) return true;
        Pattern compiled = PATTERNS.get(key);
        return (compiled == null ? pattern(key) : compiled).matcher(normalized).find();
    }

    static Pattern pattern(String key) {
        List<String> variants = new ArrayList<>();
        if (!key.equals("rag") && !key.equals("make")) variants.add(key);
        ALIASES.forEach((alias, full) -> { if (full.equals(key)) variants.add(alias); });
        String alternatives = String.join("|", variants.stream().map(Pattern::quote).toList());
        return Pattern.compile("(?<!" + BOUNDARY + ")(?:" + alternatives + ")"
            + (key.equals("react") ? "(?!\\s+native)" : "") + "(?!" + BOUNDARY + ")");
    }

    public static String key(String text) {
        String plain = clean(text).strip().replaceAll("\\s+", " ");
        return ALIASES.getOrDefault(plain, plain);
    }

    static String clean(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
