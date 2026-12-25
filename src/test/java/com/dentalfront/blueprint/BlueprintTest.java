package com.dentalfront.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.dentalfront.AppConfiguration;
import com.dentalfront.platform.Passwords;
import com.dentalfront.platform.PhoneCodes;
import com.dentalfront.platform.Secrets;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.dropwizard.testing.ResourceHelpers;
import io.dropwizard.testing.junit5.DropwizardAppExtension;
import io.dropwizard.testing.junit5.DropwizardExtensionsSupport;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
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
 * against the API spec, and what its WHEN part does must follow one route of the sequence diagram. Every route must be used by a scenario.
 */
@ExtendWith(DropwizardExtensionsSupport.class)
class BlueprintTest {
    private static final DropwizardAppExtension<AppConfiguration> APP =
            new DropwizardAppExtension<>(Recorder.class, ResourceHelpers.resourceFilePath("test.yml"));

    private static final UUID PRACTICE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final String CHECK = "check-every-request";

    private final Jdbi jdbi = Jdbi.create("jdbc:h2:mem:trial;DB_CLOSE_DELAY=-1", "sa", "");
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newHttpClient();
    private final Contract contract = new Contract(BlueprintAgreesTest.API);
    private final JsonNode needed = new ObjectMapper(new YAMLFactory()).readTree(BlueprintAgreesTest.PERMISSIONS.toFile()).path("requests");
    private final List<UseCase> useCases = UseCase.readAll(BlueprintAgreesTest.USE_CASES);
    private final UseCase check = useCases.stream().filter(u -> u.name.equals(CHECK)).findFirst().orElseThrow();
    private final Map<Pattern, Step> steps = new LinkedHashMap<>();

    private final Map<String, UUID> locations = new HashMap<>();
    /** What the WHEN part of the scenario did, request by request. */
    private final List<String> did = new ArrayList<>();
    private final List<String> links = new ArrayList<>();
    private String phase;
    private String cookie;
    private String email;
    private String setupKey;
    private String guardRoute;
    private HttpResponse<String> answer;
    private String code;

    private interface Step {
        void run(Matcher words) throws Exception;
    }

    BlueprintTest() throws IOException {
        // Who is signed in, and time
        step("nobody is signed in", w -> cookie = "");
        step("the (owner|hygienist|assistant) is signed in", w -> signedInAs(w.group(1)));
        step("(\\d+) (minutes|days) (?:have passed|pass)", w -> Recorder.CLOCK.pass(
                Duration.of(Long.parseLong(w.group(1)), w.group(2).equals("days") ? ChronoUnit.DAYS : ChronoUnit.MINUTES)));
        step("the user can use the app", w -> assertEquals("201 CREATED", nextRequest()));
        step("the next request answers (\\d+ [A-Z_]+)", w -> assertEquals(w.group(1), nextRequest()));

        // Signing in and out
        step("a user \"([^\"]+)\" with the password \"([^\"]+)\"", w -> addUser(w.group(1), "HYGIENIST", w.group(2)));
        step("the user signs in with (`.+)", w -> signIn(details(w.group(1))));
        step("(\\d+) failed sign-ins for \"([^\"]+)\"", w -> {
            for (int i = 0; i < Integer.parseInt(w.group(1)); i++) {
                signIn(Map.of("email", w.group(2), "password", "wrong"));
                assertEquals("401 SIGN_IN_FAILED", answered());
            }
        });
        step("the user enters the right `code`", w -> enterCode(rightCode(phoneKey(email))));
        step("the user enters a wrong `code`", w -> enterCode(wrongCode(phoneKey(email))));
        step("the user enters a wrong code (\\d+) times", w -> {
            for (int i = 0; i < Integer.parseInt(w.group(1)); i++) {
                enterCode(wrongCode(phoneKey(email)));
                assertEquals("401 CODE_FAILED", answered());
            }
        });
        step("the user signs out", w -> send("DELETE", "/v1/sessions/current", null));

        // Invitations
        step("the (owner|assistant) invites a user with (`.+)", w -> {
            signedInAs(w.group(1));
            send("POST", "/v1/users", details(w.group(2)));
            if (answer.statusCode() == 201) {
                links.add(json.readTree(answer.body()).path("link").asText());
            }
        });
        step("the person opens the `link`", w -> openLink(links.get(links.size() - 1)));
        step("the person accepts with (`password` \"[^\"]*\") and (the right|a wrong) `code`", w -> {
            Map<String, String> body = details(w.group(1));
            body.put("link", links.get(links.size() - 1));
            body.put("code", w.group(2).equals("the right") ? rightCode(setupKey) : wrongCode(setupKey));
            send("PUT", "/v1/invitations/acceptance", body);
        });
        step("the earlier link answers (\\d+ [A-Z_]+)", w -> {
            openLink(links.get(0));
            assertEquals(w.group(1), answered());
        });
        step("there is no login for \"([^\"]+)\"", w -> assertEquals(0, count("SELECT COUNT(*) FROM app_user WHERE email = ?", w.group(1))));
        step("\"([^\"]+)\" can sign in with the password \"([^\"]+)\" as \"([A-Z]+)\"", w -> {
            signIn(Map.of("email", w.group(1), "password", w.group(2)));
            enterCode(rightCode(phoneKey(w.group(1))));
            assertEquals("200 OK", answered());
            assertEquals(w.group(3), json.readTree(answer.body()).path("role").asText());
        });

        // Patients
        step("a nursing home \"(.+)\"", w -> addLocation(PRACTICE, w.group(1)));
        step("another practice's nursing home \"(.+)\"", w -> addLocation(UUID.randomUUID(), w.group(1)));
        step("a patient \"(.+)\" born \"(.+)\" at \"(.+)\"", w -> {
            add(patientAt(w.group(1), w.group(2), locations.get(w.group(3))));
            assertEquals(201, answer.statusCode());
        });
        step("the audit log is failing", w -> Recorder.auditFails = true);
        step("the user adds \"(.+)\" born \"(.+)\" at \"(.+)\"",
                w -> add(patientAt(w.group(1), w.group(2), locations.get(w.group(3)))));
        step("the user adds \"(.+)\" born \"(.+)\" at an unknown location",
                w -> add(patientAt(w.group(1), w.group(2), UUID.randomUUID())));
        step("the user adds a patient at \"([^\"]+)\" with (`.+)", w -> {
            Map<String, Object> body = new HashMap<>(details(w.group(2)));
            body.put("locationId", locations.get(w.group(1)));
            add(body);
        });
        step("the answer is (\\d+ [A-Z_]+)", w -> assertEquals(w.group(1), answered()));
        step("the practice has (\\d+) patients?",
                w -> assertEquals(Integer.parseInt(w.group(1)), count("SELECT COUNT(*) FROM patient WHERE practice_id = ?", PRACTICE)));
        step("the saved patient at \"([^\"]+)\" has (`.+)", w -> {
            Map<String, String> expected = details(w.group(2));
            Map<String, String> saved = saved(locations.get(w.group(1)));
            saved.keySet().retainAll(expected.keySet());
            assertEquals(expected, saved);
        });
        step("the audit log has (\\d+) \"(.+)\" entr(?:y|ies)", w -> assertEquals(Integer.parseInt(w.group(1)),
                count("SELECT COUNT(*) FROM (SELECT practice_id, event FROM audit_entry UNION ALL SELECT practice_id, event FROM sign_in_entry)"
                        + " WHERE practice_id = ? AND event = ?", PRACTICE, w.group(2))));
    }

    @TestFactory
    Stream<DynamicTest> blueprint() {
        List<DynamicTest> tests = new ArrayList<>();
        for (UseCase useCase : useCases) {
            TreeSet<String> unused = new TreeSet<>(useCase.routes.keySet());
            useCase.scenarios.forEach((name, sentences) -> tests.add(DynamicTest.dynamicTest(useCase.name + ": " + name, () -> {
                reset();
                for (UseCase.Sentence sentence : sentences) {
                    if (sentence.phase().equals("THEN") && !phase.equals("THEN")) {
                        assertNotNull(answer, "The scenario never calls the application");
                        unused.remove(useCase == check ? guardRoute : follow(useCase));
                    }
                    phase = sentence.phase();
                    run(sentence.words());
                }
                assertEquals("THEN", phase, "The scenario checks nothing");
            })));
            tests.add(DynamicTest.dynamicTest(useCase.name + ": every route has a scenario",
                    () -> assertTrue(unused.isEmpty(), "No passing scenario follows: " + unused)));
        }
        assertTrue(!tests.isEmpty(), "There are no use cases");
        return tests.stream();
    }

    /**
     * What the WHEN part did must be the last part of one route, starting at a web request. What comes before it on the
     * route was prepared by the GIVEN part. A crash (500) may stop partway.
     */
    private String follow(UseCase useCase) {
        boolean crashed = did.get(did.size() - 1).startsWith("ANSWER 500");
        List<String> seen = crashed ? did.subList(0, did.size() - 1) : did;
        TreeSet<String> followed = new TreeSet<>();
        useCase.routes.forEach((name, route) -> {
            for (int from = 0; from < route.size(); from++) {
                List<String> rest = route.subList(from, route.size());
                if (rest.get(0).startsWith("WebApp -> ") && (crashed
                        ? rest.size() > seen.size() && rest.subList(0, seen.size()).equals(seen) : rest.equals(seen))) {
                    followed.add(name);
                }
            }
        });
        assertTrue(!followed.isEmpty(), () -> "The code did not follow any route of the diagram. It did:\n  " + String.join("\n  ", did));
        if (crashed) {
            return "";
        }
        assertEquals(1, followed.size(), "The WHEN part fits several routes, so start it earlier: " + followed);
        return followed.first();
    }

    /** Every request that is not public, in any scenario, must follow a route of the check that comes first. */
    private String followGuard(String operation) {
        List<String> seen = new ArrayList<>(Recorder.GUARD_CALLS);
        if (needed.path(operation).asText().equals("PUBLIC")) {
            assertEquals(List.of(), seen, operation + " is public, so nothing is checked first");
            return "";
        }
        seen.add(0, "WebApp -> AuthFilter : ANY /v1/**");
        if (Recorder.CALLS.isEmpty()) {
            seen.add("ANSWER " + answered());
        }
        return check.routes.entrySet().stream().filter(route -> route.getValue().equals(seen)).map(Map.Entry::getKey).findFirst()
                .orElseGet(() -> fail("The check before " + operation + " did not follow its diagram. It did:\n  " + String.join("\n  ", seen)));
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
        did.clear();
        links.clear();
        phase = "";
        email = null;
        setupKey = null;
        guardRoute = null;
        answer = null;
        code = null;
        jdbi.useHandle(h -> List.of("audit_entry", "sign_in_entry", "app_session", "app_user", "coverage", "patient_location", "patient", "location")
                .forEach(table -> h.execute("DELETE FROM " + table)));
        signedInAs("hygienist");
    }

    private void addUser(String address, String role, String password) {
        jdbi.useHandle(h -> h.execute("INSERT INTO app_user (practice_id, id, name, email, role, password_hash, code_secret, invited_at, failures)"
                        + " VALUES (?, ?, 'Made Up', ?, ?, ?, ?, ?, 0)", PRACTICE, UUID.randomUUID(), address, role,
                Passwords.hash(password, 1000), PhoneCodes.newKey(), OffsetDateTime.now(Recorder.CLOCK)));
    }

    /** Puts a ready session in the database, so that only the sign-in scenarios depend on signing in. */
    private void signedInAs(String who) {
        String address = who + "@example.test";
        if (count("SELECT COUNT(*) FROM app_user WHERE email = ?", address) == 0) {
            addUser(address, who.toUpperCase(), "made-up-pass-0");
        }
        cookie = Secrets.random();
        OffsetDateTime now = OffsetDateTime.now(Recorder.CLOCK);
        jdbi.useHandle(h -> h.execute("INSERT INTO app_session (token_hash, practice_id, user_id, state, started_at, last_used_at)"
                + " SELECT ?, practice_id, id, 'ACTIVE', ?, ? FROM app_user WHERE email = ?", Secrets.hash(cookie), now, now, address));
    }

    private void signIn(Map<String, String> body) throws Exception {
        email = body.get("email");
        send("POST", "/v1/sessions", body);
    }

    private void enterCode(String number) throws Exception {
        send("PUT", "/v1/sessions/current/code", Map.of("code", number));
    }

    private void openLink(String link) throws Exception {
        send("POST", "/v1/invitations/lookup", Map.of("link", link));
        if (answer.statusCode() == 201) {
            setupKey = json.readTree(answer.body()).path("setupKey").asText();
        }
    }

    private String phoneKey(String address) {
        return jdbi.withHandle(h -> h.select("SELECT code_secret FROM app_user WHERE email = ?", address).mapTo(String.class).one());
    }

    private static String rightCode(String key) {
        return PhoneCodes.codeAt(key, Recorder.CLOCK.instant());
    }

    private static String wrongCode(String key) {
        int number = Integer.parseInt(rightCode(key));
        String wrong;
        do {
            number = (number + 1) % 1_000_000;
            wrong = String.format("%06d", number);
        } while (PhoneCodes.matches(wrong, key, Recorder.CLOCK.instant()));
        return wrong;
    }

    private String nextRequest() throws Exception {
        addLocation(PRACTICE, "Next Home");
        add(patientAt("Next Test", "1950-01-01", locations.get("Next Home")));
        return answered();
    }

    private String answered() {
        return answer.statusCode() + " " + code;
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

    private void add(Map<String, Object> patient) throws Exception {
        send("POST", "/v1/patients", patient);
    }

    /** Sends one request and checks what holds for all of them: the API spec, the check before it, and the cookie. */
    private void send(String method, String path, Map<String, ?> body) throws Exception {
        Recorder.CALLS.clear();
        Recorder.GUARD_CALLS.clear();
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + APP.getLocalPort() + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (!cookie.isEmpty()) {
            request.header("Cookie", "session=" + cookie);
        }
        answer = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        code = switch (answer.statusCode()) {
            case 200 -> "OK";
            case 201 -> "CREATED";
            default -> json.readTree(answer.body()).path("code").asText();
        };
        contract.check(method, path, answer.statusCode(), answer.body());
        String route = followGuard(contract.operation(method, path));
        if (phase.equals("WHEN")) {
            guardRoute = route;
            did.addAll(Recorder.CALLS);
            did.add("ANSWER " + answered());
        }
        answer.headers().firstValue("Set-Cookie").ifPresent(this::keepCookie);
    }

    /** Signing out empties the cookie. The test keeps the old one, to see that the application no longer accepts it. */
    private void keepCookie(String header) {
        for (String part : List.of("HttpOnly", "Secure", "SameSite=Strict")) {
            assertTrue(List.of(header.split("; ")).contains(part), "The session cookie is not " + part);
        }
        String value = header.substring(header.indexOf('=') + 1, header.indexOf(';'));
        if (!value.isEmpty()) {
            assertTrue(!answer.body().contains(value), "The session's secret is in the answer");
            cookie = value;
        }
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
