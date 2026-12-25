package com.dentalfront.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Checks that the use cases, the API spec and the class diagram agree with each other, and the classes with them. */
class BlueprintAgreesTest {
    static final Path USE_CASES = Path.of("blueprint/use-cases");
    static final Path API = Path.of("blueprint/openapi/dentalfront.yaml");
    static final Path CLASSES = Path.of("blueprint/class-diagram");
    static final Path PERMISSIONS = Path.of("blueprint/permissions.yaml");
    /** The exceptions that rule 21 names. */
    private static final Set<String> BEFORE_THE_PRACTICE_IS_KNOWN = Set.of("JdbiUserRepository.java", "JdbiSessionRepository.java");

    private final ClassDiagram classes = new ClassDiagram(CLASSES);
    private final JsonNode api = new ObjectMapper(new YAMLFactory()).readTree(API.toFile());

    BlueprintAgreesTest() throws IOException {
    }

    @Test
    void everyEndpointHasAUseCase() throws IOException {
        Set<String> spec = new TreeSet<>();
        api.path("paths").fields().forEachRemaining(path -> path.getValue().fieldNames()
                .forEachRemaining(key -> {
                    if (!key.equals("parameters")) {
                        spec.add(key.toUpperCase() + " " + path.getKey());
                    }
                }));
        Set<String> drawn = new TreeSet<>();
        UseCase.readAll(USE_CASES).forEach(u -> drawn.addAll(u.requests));
        drawn.remove("ANY /v1/**"); // stands for every request that needs a sign-in
        assertEquals(spec, drawn, "Endpoints in the API spec, then in the sequence diagrams");
    }

    @Test
    void everyRequestSaysWhoMayMakeIt() throws IOException {
        JsonNode listed = new ObjectMapper(new YAMLFactory()).readTree(PERMISSIONS.toFile());
        Map<String, String> operations = new TreeMap<>();
        api.path("paths").fields().forEachRemaining(path -> path.getValue().fields().forEachRemaining(method -> {
            if (!method.getKey().equals("parameters")) {
                operations.put(method.getKey().toUpperCase() + " " + path.getKey(), method.getValue().path("operationId").asText());
            }
        }));
        Set<String> requests = new TreeSet<>();
        listed.path("requests").fieldNames().forEachRemaining(requests::add);
        assertEquals(new TreeSet<>(operations.values()), requests, "Requests in the API spec, then in permissions.yaml");
        Set<String> known = new TreeSet<>(Set.of("PUBLIC", "SIGNED_IN"));
        listed.path("roles").fieldNames().forEachRemaining(known::add);
        listed.path("requests").forEach(needed -> assertTrue(known.contains(needed.asText()), needed + " is not a permission"));
        for (UseCase useCase : UseCase.readAll(USE_CASES)) {
            Set<String> needed = new TreeSet<>();
            useCase.requests.stream().filter(operations::containsKey)
                    .forEach(request -> needed.add(listed.path("requests").path(operations.get(request)).asText()));
            assertEquals(needed, new TreeSet<>(useCase.permissions), "What permissions.yaml says, then the Permission line of " + useCase.name);
        }
    }

    @Test
    void everyRequestFieldIsInAScenario() throws IOException {
        String scenarios = UseCase.readAll(USE_CASES).stream().flatMap(u -> u.scenarios.values().stream())
                .flatMap(java.util.List::stream).map(UseCase.Sentence::words).collect(Collectors.joining("\n"));
        Set<String> missing = new TreeSet<>();
        for (JsonNode ref : api.findValues("requestBody")) {
            String schema = ref.at("/content/application~1json/schema/$ref").asText();
            api.at(schema.substring(1)).path("properties").fieldNames().forEachRemaining(field -> {
                boolean byName = scenarios.contains("`" + field + "`");
                if (!byName && !field.equals("locationId")) { // locationId is written as the place's name
                    missing.add(field);
                }
            });
        }
        assertEquals(Set.of(), missing, "Request fields that no scenario mentions");
    }

    @Test
    void everyCallIsInTheClassDiagram() throws IOException {
        Set<String> methods = new TreeSet<>();
        classes.types.values().forEach(t -> t.methods().forEach(m -> methods.add(t.name() + "." + m.name() + "("
                + m.params().stream().map(ClassDiagram.Param::name).collect(Collectors.joining(", ")) + ")")));
        for (UseCase useCase : UseCase.readAll(USE_CASES)) {
            Set<String> unknown = new TreeSet<>(useCase.calls);
            unknown.removeAll(methods);
            assertEquals(Set.of(), unknown, "Calls in " + useCase.name + " that the class diagram does not have");
        }
    }

    @Test
    void everyImplementationIsAsDrawn() throws ClassNotFoundException {
        for (ClassDiagram.Type type : classes.types.values()) {
            if (!type.kind().equals("class") || type.mark() != null) {
                continue;
            }
            Class<?> java = Class.forName(type.javaName());
            String implemented = classes.implementations.get(type.name());
            assertEquals(Set.of(implemented), Arrays.stream(java.getInterfaces()).map(Class::getSimpleName)
                    .collect(Collectors.toSet()), "What " + type.name() + " implements");
            Set<String> allowed = Arrays.stream(java.getInterfaces()[0].getMethods()).map(m -> m.getName())
                    .collect(Collectors.toSet());
            assertEquals(Set.of(), Arrays.stream(java.getDeclaredMethods()).filter(m -> Modifier.isPublic(m.getModifiers()))
                    .map(m -> m.getName()).filter(m -> !allowed.contains(m)).collect(Collectors.toSet()),
                    "Public methods of " + type.name() + " that its interface does not have");
            Set<String> used = Arrays.stream(java.getConstructors()[0].getParameterTypes())
                    .filter(p -> classes.types.containsKey(p.getSimpleName()))
                    .map(Class::getSimpleName).collect(Collectors.toCollection(TreeSet::new));
            assertEquals(classes.uses.getOrDefault(type.name(), new TreeSet<>()), used, "What " + type.name() + " uses");
        }
        classes.types.values().stream().filter(t -> t.kind().equals("interface")).forEach(t ->
                assertTrue(classes.implementations.containsValue(t.name()), t.name() + " has no implementation in the diagram"));
    }

    /** platform is left out: it also holds plumbing, such as error mapping, that no use case names. */
    @Test
    void noClassIsMissingFromTheDiagram() throws IOException {
        Set<String> undrawn = new TreeSet<>();
        for (String module : classes.types.values().stream().map(ClassDiagram.Type::module).collect(Collectors.toSet())) {
            Path folder = Path.of("src/main/java/com/dentalfront", module);
            if (module.equals("platform") || !Files.exists(folder)) {
                continue;
            }
            try (var files = Files.walk(folder)) {
                files.map(f -> f.getFileName().toString()).filter(f -> f.endsWith(".java"))
                        .map(f -> f.replace(".java", "")).filter(f -> !classes.types.containsKey(f)).forEach(undrawn::add);
            }
        }
        assertEquals(Set.of(), undrawn, "Classes that the class diagram does not have");
    }

    /** A text search, so it proves the filter is present in each statement, not that it is right. */
    @Test
    void everyDatabaseStatementNamesThePractice() throws IOException {
        Set<String> unsafe = new TreeSet<>();
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java") && !BEFORE_THE_PRACTICE_IS_KNOWN.contains(f.getFileName().toString())).toList()) {
                Matcher sql = Pattern.compile("\"(?:SELECT|INSERT|UPDATE|DELETE) (?:[^\"]|\"\\s*\\+\\s*\")*\"")
                        .matcher(Files.readString(file));
                while (sql.find()) {
                    if (!sql.group().contains("practice_id")) {
                        unsafe.add(file.getFileName() + ": " + sql.group());
                    }
                }
            }
        }
        assertEquals(Set.of(), unsafe, "Database statements without practice_id");
    }

    @Test
    void apiDataStaysInTheResources() throws IOException {
        Set<String> leaks = new TreeSet<>();
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                boolean allowed = file.toString().endsWith("Resource.java") || file.toString().contains("/platform/");
                Matcher used = Pattern.compile("generated\\.model\\.([\\w*]+)").matcher(Files.readString(file));
                while (used.find()) {
                    if (!allowed && !used.group(1).equals("ErrorCodeDto")) {
                        leaks.add(file.getFileName() + ": " + used.group(1));
                    }
                }
            }
        }
        assertEquals(Set.of(), leaks, "API data classes used outside a resource");
    }

    @Test
    void listsOfValuesAreTheSameInTheApiSpec() {
        for (ClassDiagram.Type type : classes.types.values()) {
            JsonNode schema = api.at("/components/schemas/" + type.name() + "/enum");
            if (type.kind().equals("enum") && schema.isArray()) {
                Set<String> inSpec = new TreeSet<>();
                schema.forEach(value -> inSpec.add(value.asText()));
                assertEquals(inSpec, new TreeSet<>(type.constants()), "Values of " + type.name());
            }
        }
    }

    @Test
    void errorCodesAreExactlyThoseDrawn() throws IOException {
        Set<String> spec = new TreeSet<>();
        api.at("/components/schemas/ErrorCode/enum").forEach(code -> spec.add(code.asText()));
        Set<String> drawn = new TreeSet<>(Set.of("FAILED", "LOCKED")); // any request can end with these two
        UseCase.readAll(USE_CASES).forEach(u -> u.routes.values().forEach(steps -> steps.stream()
                .filter(step -> step.matches("ANSWER [45]\\d\\d .+")).forEach(step -> drawn.add(step.substring(11)))));
        assertEquals(spec, drawn, "Error codes in the API spec, then in the sequence diagrams");
    }
}
