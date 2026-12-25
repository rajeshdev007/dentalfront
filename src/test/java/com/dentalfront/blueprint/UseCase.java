package com.dentalfront.blueprint;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one use case file: the scenarios in its description, and every route through its sequence diagram.
 * In the diagram it understands calls, answers to the web app, alt/else and "group one transaction". Lines to or from
 * an actor and returns between classes are for the reader only. Anything else is an error, never ignored.
 */
final class UseCase {
    private static final Pattern STEP = Pattern.compile("- (GIVEN|WHEN|THEN|AND) (.+)");
    private static final Pattern SCENARIO = Pattern.compile("- \\*\\*Scenario: (.+)\\*\\*");
    private static final Pattern MESSAGE = Pattern.compile("(\\w+) (-->|->) (\\w+) : (.+)");
    private static final Pattern CALL = Pattern.compile("(\\w+)\\((.*)\\)");
    private static final Pattern FOR_READER = Pattern.compile("(@startuml|@enduml|!include|title |participant |box |end box).*");

    final String name;
    final Map<String, List<Sentence>> scenarios = new LinkedHashMap<>();
    /** The permissions named in the description, or PUBLIC or SIGNED_IN. */
    final Set<String> permissions = new HashSet<>();
    /** Route name (its branch labels) to its steps. */
    final Map<String, List<String>> routes = new LinkedHashMap<>();
    /** Web requests, such as "POST /v1/patients". */
    final Set<String> requests = new HashSet<>();
    /** Calls as written, such as "PatientService.register(ctx, newPatient)". */
    final Set<String> calls = new HashSet<>();

    /** One step of a scenario. An AND belongs to the GIVEN, WHEN or THEN above it. */
    record Sentence(String phase, String words) {
    }

    private final Set<String> actors = new HashSet<>();
    private final List<String> lines = new ArrayList<>();
    private int at;

    static List<UseCase> readAll(Path folder) throws IOException {
        List<UseCase> all = new ArrayList<>();
        try (var files = Files.list(folder)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".md")).sorted().toList()) {
                all.add(new UseCase(file));
            }
        }
        return all;
    }

    private UseCase(Path file) throws IOException {
        name = file.getFileName().toString().replace(".md", "");
        String text = Files.readString(file);
        int description = text.indexOf("\n## Description\n");
        int diagram = text.indexOf("\n## Sequence diagram\n");
        int start = text.indexOf("```plantuml\n", Math.max(diagram, 0));
        int end = text.indexOf("\n```", start + 1);
        if (description < 0 || diagram < description || start < 0 || end < 0) {
            throw problem("needs a Description, then a Sequence diagram with a plantuml block");
        }
        readScenarios(text.substring(description, diagram));
        readRoutes(text.substring(start + 12, end));
    }

    private IllegalArgumentException problem(String what) {
        return new IllegalArgumentException("Use case " + name + ": " + what);
    }

    private void readScenarios(String description) {
        String rule = null;
        List<Sentence> steps = null;
        String phase = null;
        for (String raw : description.split("\n")) {
            String line = raw.strip();
            Matcher m;
            if (line.startsWith("### Rule: ")) {
                if (rule != null && steps == null) {
                    throw problem("no scenario for the rule \"" + rule + "\"");
                }
                rule = line.substring(10);
                steps = null;
            } else if ((m = SCENARIO.matcher(line)).matches()) {
                steps = new ArrayList<>();
                phase = null;
                if (scenarios.put(m.group(1), steps) != null) {
                    throw problem("two scenarios are called " + m.group(1));
                }
            } else if (steps != null && (m = STEP.matcher(line)).matches()) {
                phase = m.group(1).equals("AND") ? phase : m.group(1);
                if (phase == null) {
                    throw problem("a scenario starts with AND: " + line);
                }
                steps.add(new Sentence(phase, m.group(2)));
            } else if (line.startsWith("**Permission:**")) {
                Matcher name = Pattern.compile("[A-Z]+(?:_[A-Z]+)*(?![a-z])").matcher(line.substring(15));
                while (name.find()) {
                    permissions.add(name.group());
                }
            } else if (line.startsWith("- ") || line.startsWith("#### ")) {
                throw problem("cannot read \"" + line + "\"");
            }
        }
        if (steps == null) {
            throw problem("no scenario for the rule \"" + rule + "\"");
        }
    }

    private void readRoutes(String diagram) {
        for (String raw : diagram.split("\n")) {
            String line = raw.strip();
            if (line.startsWith("actor ")) {
                actors.add(line.substring(6));
            } else if (!line.isEmpty() && !line.startsWith("'") && !FOR_READER.matcher(line).matches()) {
                lines.add(line);
            }
        }
        for (Route r : block(List.of(new Route("", List.of())))) {
            if (routes.put(r.name, r.steps) != null) {
                throw problem("two routes share the name " + r.name);
            }
        }
        if (at != lines.size()) {
            throw problem("unexpected \"" + lines.get(at) + "\"");
        }
    }

    private record Route(String name, List<String> steps) {
        Route plus(String step) {
            List<String> more = new ArrayList<>(steps);
            more.add(step);
            return new Route(name, more);
        }

        Route into(String branch) {
            return new Route(name.isEmpty() ? branch : name + " > " + branch, steps);
        }
    }

    /** Reads until the end of the current block. */
    private List<Route> block(List<Route> in) {
        List<Route> now = in;
        while (at < lines.size()) {
            String line = lines.get(at);
            if (line.equals("end") || line.startsWith("else ")) {
                return now;
            }
            at++;
            if (line.startsWith("alt ")) {
                List<Route> out = new ArrayList<>();
                String label = line.substring(4);
                while (true) {
                    String branch = label;
                    out.addAll(block(now.stream().map(r -> r.into(branch)).toList()));
                    String close = close();
                    if (close.equals("end")) {
                        break;
                    }
                    label = close.substring(5);
                }
                now = out;
            } else if (line.equals("group one transaction")) {
                now = add(block(add(now, "BEGIN")), "COMMIT");
                close();
            } else {
                String step = step(line);
                if (step != null) {
                    now = add(now, step);
                }
            }
        }
        return now;
    }

    private String close() {
        if (at >= lines.size()) {
            throw problem("an alt or group has no end");
        }
        return lines.get(at++);
    }

    private static List<Route> add(List<Route> routes, String step) {
        return routes.stream().map(r -> r.plus(step)).toList();
    }

    private String step(String line) {
        Matcher m = MESSAGE.matcher(line);
        if (!m.matches()) {
            throw problem("cannot read \"" + line + "\"");
        }
        String from = m.group(1);
        String to = m.group(3);
        String label = m.group(4);
        if (actors.contains(from) || actors.contains(to)) {
            return null;
        }
        if (m.group(2).equals("-->")) {
            return to.equals("WebApp") ? "ANSWER " + label : null;
        }
        if (from.equals("WebApp")) {
            requests.add(label);
            return line;
        }
        Matcher call = CALL.matcher(label);
        if (!call.matches()) {
            throw problem("not a method call: " + line);
        }
        calls.add(to + "." + label);
        int args = call.group(2).isBlank() ? 0 : call.group(2).split(",").length;
        return from + " -> " + to + " : " + call.group(1) + "/" + args;
    }
}
