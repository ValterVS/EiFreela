package br.dev.valtersilva.eifreela.intelligence;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

final class Matching {
    static final String VERSION = "matching-v1";
    private static final List<String> TECHNOLOGIES = List.of("Java", "Spring Boot", "Python", "JavaScript", "TypeScript",
        "React", "React Native", "Next.js", "PostgreSQL", "Docker", "Git", "GitHub", "API REST", "Shopify",
        "AutoDS", "Node.js", "Angular", "Vue", "PHP", "WordPress", "AWS", "MySQL", "Kotlin", "Flutter", "C#", ".NET");
    private static final Map<String, String> ALIASES = Map.ofEntries(
        Map.entry("postgres", "postgresql"), Map.entry("nextjs", "next.js"), Map.entry("next js", "next.js"),
        Map.entry("nodejs", "node.js"), Map.entry("node js", "node.js"), Map.entry("js", "javascript"),
        Map.entry("ts", "typescript"), Map.entry("apis rest", "api rest"), Map.entry("rest api", "api rest"),
        Map.entry("reactjs", "react"), Map.entry("react.js", "react"), Map.entry("springboot", "spring boot")
    );
    private static final Pattern REQUIRED = Pattern.compile("(?im)^\\s*(?:requisito(?:s)? obrigat[oó]rio(?:s)?|obrigat[oó]rio(?:s)?|mandatory|required)\\s*:\\s*([^\\r\\n]+)");
    private static final Pattern PERIOD = Pattern.compile("(?i)(\\d{1,3})\\s*(?:h|horas?)\\s*(?:/|por\\s+)(?:semana|week)\\b");
    private static final Pattern SKILL_LEVEL = Pattern.compile("(?i)\\b(estudando|b[aá]sico|intermedi[aá]rio|avan[cç]ado|especialista|beginner|intermediate|advanced|expert)\\b");
    private static final Map<String, Integer> LEVELS = Map.of("LEARNING", 1, "BASIC", 2, "INTERMEDIATE", 3, "ADVANCED", 4, "EXPERT", 5);

    private Matching() {}

    static Result evaluate(String text, String category, JsonNode profile, List<Project> projects,
                           IntelligenceSettings.Weights weights, Extraction.Result extraction) {
        weights.validate();
        var skills = new LinkedHashMap<String, Skill>();
        for (var row : profile.path("skills")) {
            String name = row.path("name").asText();
            if (!name.isBlank()) {
                skills.put(key(name), new Skill(name, LEVELS.get(row.path("level").asText()), row.path("level").asText()));
            }
        }
        var dictionary = new LinkedHashSet<>(TECHNOLOGIES);
        skills.values().forEach(skill -> dictionary.add(skill.name()));
        var tech = new LinkedHashMap<String, String>();
        for (String candidate : dictionary) {
            if (mentions(text, candidate)) tech.putIfAbsent(key(candidate), candidate);
        }
        var requirements = new LinkedHashSet<String>();
        var localRequired = REQUIRED.matcher(text);
        while (localRequired.find()) requirements.addAll(List.of(localRequired.group(1).split("\\s*[;,]\\s*")));
        for (Extraction.Item item : extraction.items()) {
            if (item.classification() != Extraction.Label.FACT) continue;
            if (item.category() == Extraction.Category.TECHNOLOGY) tech.putIfAbsent(key(item.text()), item.text());
            if (item.category() == Extraction.Category.MANDATORY) {
                // Data returned by the model cannot create a blocker unless the original wording also imposes it.
                String evidence = item.evidence();
                if (evidence != null && REQUIRED.matcher(evidence).find()) {
                    var labeled = REQUIRED.matcher(evidence);
                    if (labeled.find()) requirements.addAll(List.of(labeled.group(1).split("\\s*[;,]\\s*")));
                } else {
                    requirements.add("Verificar: " + item.text());
                }
            }
        }
        List<String> technologyEvidence = new ArrayList<>();
        List<String> gaps = new ArrayList<>();
        List<Integer> levels = new ArrayList<>();
        tech.forEach((normalized, name) -> {
            Skill skill = skills.get(normalized);
            if (skill == null || skill.level() == null) {
                gaps.add(name + ": domínio não confirmado.");
            } else {
                levels.add(skill.level());
                technologyEvidence.add(skill.name() + " · " + label(skill.code()) + " (perfil)");
                if (skill.level() == 1) gaps.add(name + ": em estudo.");
            }
        });

        Integer weekly = profile.path("weeklyHours").isInt() ? profile.path("weeklyHours").asInt() : null;
        var availability = PERIOD.matcher(text);
        Integer requiredHours = availability.find() ? Integer.valueOf(availability.group(1)) : null;
        if (requiredHours != null && (requiredHours < 1 || requiredHours > 168)) requiredHours = null;
        var blockers = new ArrayList<String>();
        var pending = new ArrayList<String>();
        var resolved = new ArrayList<String>();
        List<Integer> ratings = new ArrayList<>();
        for (String requirement : requirements) {
            if (requirement.isBlank()) continue;
            var hours = PERIOD.matcher(requirement);
            if (!requirement.startsWith("Verificar: ") && hours.find() && Integer.parseInt(hours.group(1)) <= 168) {
                int load = Integer.parseInt(hours.group(1));
                evaluateRequirement(requirement, weekly, load, blockers, pending, resolved, ratings);
                continue;
            }
            String normalized = tech.entrySet().stream().filter(e -> mentions(requirement, e.getValue()))
                .map(Map.Entry::getKey).findFirst().orElse(null);
            if (requirement.startsWith("Verificar: ") || normalized == null || !technicalRequirement(requirement, tech.get(normalized))) {
                pending.add(requirement);
                continue;
            }
            Skill skill = skills.get(normalized);
            var qualifier = SKILL_LEVEL.matcher(requirement);
            int threshold = qualifier.find() ? threshold(qualifier.group(1)) : 2;
            evaluateRequirement(requirement, skill == null ? null : skill.level(), threshold, blockers, pending, resolved, ratings);
        }

        Set<String> matchedProjects = new LinkedHashSet<>();
        List<Project> related = new ArrayList<>();
        List<Project> verified = projects.stream().filter(Project::confirmed).toList();
        for (Project project : verified) {
            List<String> hits = project.technologies().stream().map(Matching::key).filter(tech::containsKey).distinct().toList();
            if (hits.isEmpty()) continue;
            matchedProjects.addAll(hits);
            related.add(project);
        }

        Integer complexityScore = null;
        var estimate = extraction.estimate();
        if (estimate != null && estimate.complexity() != null && !levels.isEmpty()) {
            int target = switch (estimate.complexity()) { case LOW -> 2; case MEDIUM -> 3; case HIGH -> 4; };
            complexityScore = mean(levels.stream().map(level -> Math.min(100, (level * 100) / target)).toList());
        }

        List<Integer> preferences = new ArrayList<>();
        List<String> preferenceEvidence = new ArrayList<>();
        var preferred = strings(profile.path("preferredTechnologies")).stream().map(Matching::key).toList();
        var avoided = strings(profile.path("avoidedTechnologies")).stream().map(Matching::key).toList();
        for (var entry : tech.entrySet()) {
            if (avoided.contains(entry.getKey())) {
                preferences.add(0);
                preferenceEvidence.add("A evitar: " + entry.getValue());
            } else if (preferred.contains(entry.getKey())) {
                preferences.add(100);
                preferenceEvidence.add("Preferida: " + entry.getValue());
            }
        }
        var desiredCategories = strings(profile.path("categories"));
        if (category != null && !category.isBlank() && !desiredCategories.isEmpty()) {
            boolean desired = desiredCategories.stream().anyMatch(value -> key(value).equals(key(category)));
            preferences.add(desired ? 100 : 0);
            preferenceEvidence.add("Categoria: " + category);
        }

        Integer capacity = weekly == null || requiredHours == null ? null : Math.min(100, weekly * 100 / requiredHours);
        List<Factor> factors = List.of(
            new Factor("technology", weights.technology(), averageLevels(levels), "Níveis declarados nas tecnologias identificadas.", technologyEvidence),
            new Factor("mandatory", weights.mandatory(), mean(ratings), "Verificação de requisitos explícitos com dados do perfil.", resolved),
            new Factor("portfolio", weights.portfolio(), tech.isEmpty() || verified.isEmpty() ? null : matchedProjects.size() * 100 / tech.size(),
                "Tecnologias cobertas por projetos com implementação e evidência registradas.", related.stream().map(Project::name).toList()),
            new Factor("complexity", weights.complexity(), complexityScore, "Níveis do perfil comparados à complexidade estimada.",
                complexityScore == null ? List.of() : List.of(estimate.complexity().name())),
            new Factor("availability", weights.availability(), capacity, "Carga semanal explícita comparada à disponibilidade do perfil.",
                capacity == null ? List.of() : List.of(requiredHours + " h/semana solicitadas, " + weekly + " h/semana disponíveis.")),
            new Factor("preferences", weights.preferences(), mean(preferences), "Tecnologias e categorias comparadas às preferências.", preferenceEvidence)
        );
        int coverage = factors.stream().filter(Factor::known).mapToInt(Factor::weight).sum();
        int contribution = factors.stream().filter(Factor::known).mapToInt(factor -> factor.weight() * factor.score()).sum();
        return new Result(coverage == 0 ? null : (contribution + coverage / 2) / coverage, coverage, factors, blockers, pending,
            List.copyOf(tech.values()), gaps, related);
    }

    private static boolean technicalRequirement(String requirement, String technology) {
        String canonical = key(technology);
        var names = new ArrayList<String>();
        names.add(canonical);
        ALIASES.forEach((alias, full) -> { if (full.equals(canonical)) names.add(alias); });
        String matchedNames = String.join("|", names.stream().map(Pattern::quote).toList());
        String remainder = clean(requirement).replaceFirst("(?<![\\p{L}\\p{N}_])(?:" + matchedNames + ")(?![\\p{L}\\p{N}_])", "");
        return remainder.matches("[\\s()\\-:]*((nivel|level)\\s*)?(estudando|basico|intermediario|avancado|especialista|beginner|intermediate|advanced|expert)?[\\s().\\-]*");
    }

    private static void evaluateRequirement(String requirement, Integer value, int threshold, List<String> blockers,
                                            List<String> pending, List<String> resolved, List<Integer> ratings) {
        if (value == null) {
            pending.add(requirement);
        } else {
            boolean met = value >= threshold;
            ratings.add(met ? 100 : 0);
            String reason = requirement + " · perfil: " + value + " / exigido: " + threshold;
            resolved.add(reason);
            if (!met) blockers.add(reason);
        }
    }

    private static int threshold(String level) {
        return switch (key(level)) {
            case "estudando" -> 1;
            case "intermediario", "intermediate" -> 3;
            case "avancado", "advanced" -> 4;
            case "especialista", "expert" -> 5;
            default -> 2;
        };
    }

    private static String label(String level) {
        return switch (level) {
            case "LEARNING" -> "Estudando"; case "BASIC" -> "Básico"; case "INTERMEDIATE" -> "Intermediário";
            case "ADVANCED" -> "Avançado"; case "EXPERT" -> "Especialista"; default -> "Desconhecido";
        };
    }

    private static Integer averageLevels(List<Integer> values) {
        return mean(values.stream().map(value -> value * 20).toList());
    }
    private static Integer mean(Collection<Integer> values) {
        return values.isEmpty() ? null : (values.stream().mapToInt(Integer::intValue).sum() + values.size() / 2) / values.size();
    }

    static boolean mentions(String text, String name) {
        if (text == null || name == null || name.isBlank()) return false;
        String canonical = key(name);
        String normalized = clean(text);
        var variants = new ArrayList<String>();
        variants.add(canonical);
        ALIASES.forEach((alias, full) -> { if (full.equals(canonical)) variants.add(alias); });
        String alternatives = String.join("|", variants.stream().map(Pattern::quote).toList());
        String compound = canonical.equals("react") ? "(?!\\s+native)" : "";
        return Pattern.compile("(?<![\\p{L}\\p{N}_])(?:" + alternatives + ")" + compound + "(?![\\p{L}\\p{N}_])")
            .matcher(normalized).find();
    }

    static String key(String text) {
        String plain = clean(text).strip().replaceAll("\\s+", " ");
        return ALIASES.getOrDefault(plain, plain);
    }

    private static String clean(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    static List<String> strings(JsonNode array) {
        var result = new ArrayList<String>();
        array.forEach(node -> { if (node.isTextual() && !node.asText().isBlank()) result.add(node.asText()); });
        return result;
    }

    static BigDecimal money(JsonNode node) { return node.isNumber() ? node.decimalValue() : null; }

    static BigDecimal amount(BigDecimal hourly, BigDecimal minimum, Integer hours) {
        if (hourly == null || hours == null) return null;
        BigDecimal total = hourly.multiply(BigDecimal.valueOf(hours));
        return (minimum == null ? total : total.max(minimum)).setScale(2, RoundingMode.HALF_UP);
    }

    record Project(UUID id, String name, String summary, List<String> technologies, String status,
                   String implemented, String evidence) {
        boolean confirmed() {
            return status != null && !status.equals("PLANNED") && implemented != null && !implemented.isBlank()
                && evidence != null && !evidence.isBlank();
        }
    }
    record Skill(String name, Integer level, String code) {}
    record Factor(String key, int weight, Integer score, String reason, List<String> evidence) {
        @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY) public boolean known() { return score != null; }
    }
    record Result(Integer score, int coverage, List<Factor> factors, List<String> blockers, List<String> pending,
                  List<String> technologies, List<String> gaps, List<Project> related) {}
}
