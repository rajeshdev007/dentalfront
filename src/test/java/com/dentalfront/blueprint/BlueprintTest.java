package com.dentalfront.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.dentalfront.App;
import com.dentalfront.AppConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dropwizard.testing.ResourceHelpers;
import io.dropwizard.testing.junit5.DropwizardAppExtension;
import io.dropwizard.testing.junit5.DropwizardExtensionsSupport;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Runs every scenario of every use case, word for word, against the running application. Each run is also checked
 * against the API spec and must follow one route of the sequence diagram. Every route must be used by a scenario.
 */
@ExtendWith(DropwizardExtensionsSupport.class)
class BlueprintTest {
    private static final DropwizardAppExtension<AppConfiguration> APP =
            new DropwizardAppExtension<>(Recorder.class, ResourceHelpers.resourceFilePath("test.yml"));

    private final Jdbi jdbi = Jdbi.create("jdbc:h2:mem:trial;DB_CLOSE_DELAY=-1", "sa", "");
    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, UUID> locations = new HashMap<>();
    private final Map<Pattern, Step> steps = new LinkedHashMap<>();
    private HttpResponse<String> answer;
    private String code;

    private interface Step {
        void run(Matcher words) throws Exception;
    }

    BlueprintTest() {
        step("a nursing home \"(.+)\"", w -> addLocation(App.TRIAL_PRACTICE, w.group(1)));
        step("another practice's nursing home \"(.+)\"", w -> addLocation(UUID.randomUUID(), w.group(1)));
        step("a patient \"(.+)\" born \"(.+)\" at \"(.+)\"", w -> {
            post(patientAt(w.group(1), w.group(2), locations.get(w.group(3))));
            assertEquals(201, answer.statusCode());
        });
        step("the audit log is failing", w -> Recorder.auditFails = true);
        step("the user adds \"(.+)\" born \"(.+)\" at \"(.+)\"",
                w -> post(patientAt(w.group(1), w.group(2), locations.get(w.group(3)))));
        step("the user adds \"(.+)\" born \"(.+)\" at an unknown location",
                w -> post(patientAt(w.group(1), w.group(2), UUID.randomUUID())));
        step("the user adds a patient at \"([^\"]+)\" with (`.+)", w -> {
            Map<String, Object> body = new HashMap<>(details(w.group(2)));
            body.put("locationId", locations.get(w.group(1)));
            post(body);
        });
        step("the answer is (\\d+ [A-Z_]+)", w -> assertEquals(w.group(1), answer.statusCode() + " " + code));
        step("the practice has (\\d+) patients?",
                w -> assertEquals(Integer.parseInt(w.group(1)), count("SELECT COUNT(*) FROM patient WHERE practice_id = ?", App.TRIAL_PRACTICE)));
        step("the saved patient at \"([^\"]+)\" has (`.+)", w -> {
            Map<String, String> expected = details(w.group(2));
            Map<String, String> saved = saved(locations.get(w.group(1)));
            saved.keySet().retainAll(expected.keySet());
            assertEquals(expected, saved);
        });
        step("the audit log has (\\d+) \"(.+)\" entr(?:y|ies)", w -> assertEquals(Integer.parseInt(w.group(1)),
                count("SELECT COUNT(*) FROM audit_entry WHERE practice_id = ? AND event = ?", App.TRIAL_PRACTICE, w.group(2))));
    }

    @TestFactory
    Stream<DynamicTest> blueprint() throws Exception {
        Contract contract = new Contract(BlueprintAgreesTest.API);
        List<DynamicTest> tests = new ArrayList<>();
        for (UseCase useCase : UseCase.readAll(BlueprintAgreesTest.USE_CASES)) {
            TreeSet<String> unused = new TreeSet<>(useCase.routes.keySet());
            useCase.scenarios.forEach((name, words) -> tests.add(DynamicTest.dynamicTest(useCase.name + ": " + name, () -> {
                reset();
                for (String step : words) {
                    run(step);
                }
                assertNotNull(answer, "The scenario never calls the application");
                contract.check("POST", "/v1/patients", answer.statusCode(), answer.body());
                String route = follow(useCase);
                if (route != null) {
                    unused.remove(route);
                }
            })));
            tests.add(DynamicTest.dynamicTest(useCase.name + ": every route has a scenario",
                    () -> assertTrue(unused.isEmpty(), "No passing scenario follows: " + unused)));
        }
        assertTrue(!tests.isEmpty(), "There are no use cases");
        return tests.stream();
    }

    /** The last request must match one route exactly. A crash (500) may stop partway along a route. */
    private String follow(UseCase useCase) {
        List<String> seen = new ArrayList<>(Recorder.CALLS);
        if (answer.statusCode() == 500) {
            assertTrue(useCase.routes.values().stream().anyMatch(r -> r.size() > seen.size() && r.subList(0, seen.size()).equals(seen)),
                    () -> "Left the diagram before failing:\n  " + String.join("\n  ", seen));
            return null;
        }
        seen.add("ANSWER " + answer.statusCode() + " " + code);
        for (Map.Entry<String, List<String>> route : useCase.routes.entrySet()) {
            if (route.getValue().equals(seen)) {
                return route.getKey();
            }
        }
        return fail("The code did not follow any route of the diagram. It did:\n  " + String.join("\n  ", seen));
    }

    private void step(String pattern, Step step) {
        steps.put(Pattern.compile(pattern), step);
    }

    private void run(String words) throws Exception {
        List<Map.Entry<Matcher, Step>> matches = new ArrayList<>();
        steps.forEach((pattern, step) -> {
            Matcher m = pattern.matcher(words);
            if (m.matches()) {
                matches.add(Map.entry(m, step));
            }
        });
        assertEquals(1, matches.size(), "Steps that understand \"" + words + "\"");
        matches.get(0).getValue().run(matches.get(0).getKey());
    }

    private void reset() {
        Recorder.auditFails = false;
        locations.clear();
        answer = null;
        code = null;
        jdbi.useHandle(h -> List.of("audit_entry", "coverage", "patient_location", "patient", "location")
                .forEach(table -> h.execute("DELETE FROM " + table)));
    }

    private void addLocation(UUID practice, String name) {
        UUID id = UUID.randomUUID();
        locations.put(name, id);
        jdbi.useHandle(h -> h.execute("INSERT INTO location (practice_id, id, kind, name) VALUES (?, ?, 'NURSING_HOME', ?)", practice, id, name));
    }

    private static Map<String, Object> patientAt(String name, String birthDate, UUID locationId) {
        Map<String, Object> p = new HashMap<>();
        p.put("name", name);
        p.put("birthDate", birthDate);
        p.put("locationId", locationId);
        p.put("movedInOn", "2026-01-05");
        p.put("payer", "SELF_PAY");
        return p;
    }

    private void post(Map<String, Object> body) throws Exception {
        Recorder.CALLS.clear();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + APP.getLocalPort() + "/v1/patients"))
                .header("Authorization", "Bearer " + App.TRIAL_TOKEN)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
        answer = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        code = answer.statusCode() == 201 ? "CREATED" : json.readTree(answer.body()).path("code").asText();
    }

    /** Reads `field` "value" pairs. */
    private static Map<String, String> details(String words) {
        Map<String, String> details = new LinkedHashMap<>();
        Matcher m = Pattern.compile("\\G(?:, )?`(\\w+)` \"([^\"]*)\"").matcher(words);
        int end = 0;
        while (m.find()) {
            details.put(m.group(1), m.group(2));
            end = m.end();
        }
        assertEquals(words.length(), end, "Write details as `field` \"value\", separated by commas");
        return details;
    }

    private Map<String, String> saved(UUID locationId) {
        Map<String, String> saved = new HashMap<>();
        jdbi.useHandle(h -> h.select("SELECT p.name, p.birth_date, p.first_service_date, r.from_date, c.payer, c.member_id"
                        + " FROM patient p JOIN patient_location r ON r.patient_id = p.id JOIN coverage c ON c.patient_id = p.id"
                        + " WHERE r.location_id = ?", locationId)
                .map((row, ctx) -> {
                    saved.put("name", row.getString("name"));
                    saved.put("birthDate", row.getString("birth_date"));
                    saved.put("firstServiceDate", row.getString("first_service_date"));
                    saved.put("movedInOn", row.getString("from_date"));
                    saved.put("payer", row.getString("payer"));
                    saved.put("memberId", row.getString("member_id"));
                    return saved;
                }).one());
        return saved;
    }

    private int count(String sql, Object... args) {
        return jdbi.withHandle(h -> h.select(sql, args).mapTo(Integer.class).one());
    }
}
