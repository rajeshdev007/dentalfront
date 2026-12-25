package com.dentalfront.blueprint;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reads the class diagrams, one file per module, and generates their Java interfaces, records and enums. An interface marked openapi is skipped,
 * because the API spec generates it. A line this reader does not understand is an error, never ignored.
 */
public final class ClassDiagram {
    static final String ROOT = "com.dentalfront";
    private static final Pattern TYPE = Pattern.compile("(interface|class|enum) (\\w+)(?: <<(openapi|record)>>)?( \\{)?");
    private static final Pattern METHOD = Pattern.compile("(?:(<\\w+>) )?(\\w+)\\((.*)\\): (.+)");
    private static final Pattern FIELD = Pattern.compile("(\\w+): (.+)");
    private static final Pattern IMPLEMENTS = Pattern.compile("(\\w+) <\\|\\.\\. (\\w+)");
    private static final Pattern USES = Pattern.compile("(\\w+) --> (\\w+)");
    private static final Pattern FOR_READER = Pattern.compile("(@startuml|@enduml|!include|!pragma|title |left to right|').*");
    private static final Map<String, String> JAVA = Map.of("UUID", "java.util.UUID", "LocalDate", "java.time.LocalDate",
            "OffsetDateTime", "java.time.OffsetDateTime", "List", "java.util.List", "Map", "java.util.Map",
            "Set", "java.util.Set", "Optional", "java.util.Optional", "Supplier", "java.util.function.Supplier");
    private static final List<String> PLAIN = List.of("String", "boolean", "byte", "int", "long", "void");

    public record Param(String name, String type) {
    }

    public record Method(String generic, String name, List<Param> params, String returns) {
    }

    public record Type(String module, String kind, String name, String mark, List<Method> methods, List<Param> fields,
            List<String> constants) {
        String javaName() {
            return ROOT + "." + ("openapi".equals(mark) ? "generated.api" : module) + "." + name;
        }
    }

    public final Map<String, Type> types = new LinkedHashMap<>();
    /** Implementation to its interface. */
    public final Map<String, String> implementations = new LinkedHashMap<>();
    /** Implementation to the interfaces it uses. */
    public final Map<String, TreeSet<String>> uses = new LinkedHashMap<>();

    public ClassDiagram(Path folder) throws IOException {
        try (var files = Files.list(folder)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".puml")).sorted().toList()) {
                read(file);
            }
        }
        implementations.forEach((from, to) -> known(from, to));
        uses.forEach((from, all) -> all.forEach(to -> known(from, to)));
    }

    private void read(Path file) throws IOException {
        String module = null;
        Type open = null;
        for (String raw : Files.readAllLines(file)) {
            String line = raw.strip();
            Matcher m;
            if (line.isEmpty() || FOR_READER.matcher(line).matches()) {
                continue;
            }
            if (open != null) {
                if (line.equals("}")) {
                    open = null;
                } else if (open.kind.equals("interface") && (m = METHOD.matcher(line)).matches()) {
                    open.methods.add(new Method(m.group(1), m.group(2), params(m.group(3)), m.group(4)));
                } else if ("record".equals(open.mark) && (m = FIELD.matcher(line)).matches()) {
                    open.fields.add(new Param(m.group(1), m.group(2)));
                } else if (open.kind.equals("enum") && line.matches("[A-Z][A-Z0-9_]*")) {
                    open.constants.add(line);
                } else {
                    throw new IllegalArgumentException("Class diagram, " + open.name + ": cannot read \"" + line + "\"");
                }
            } else if ((m = Pattern.compile("package (\\w+) \\{").matcher(line)).matches()) {
                module = m.group(1);
            } else if (line.equals("}")) {
                module = null;
            } else if (module != null && (m = TYPE.matcher(line)).matches()) {
                Type type = new Type(module, m.group(1), m.group(2), m.group(3), new ArrayList<>(),
                        new ArrayList<>(), new ArrayList<>());
                if (types.put(type.name, type) != null) {
                    throw new IllegalArgumentException("Class diagram: " + type.name + " appears twice");
                }
                open = m.group(4) == null ? null : type;
            } else if ((m = IMPLEMENTS.matcher(line)).matches()) {
                implementations.put(m.group(2), m.group(1));
            } else if ((m = USES.matcher(line)).matches()) {
                uses.computeIfAbsent(m.group(1), k -> new TreeSet<>()).add(m.group(2));
            } else {
                throw new IllegalArgumentException("Class diagram: cannot read \"" + line + "\"");
            }
        }
    }

    private void known(String... names) {
        for (String name : names) {
            if (!types.containsKey(name)) {
                throw new IllegalArgumentException("Class diagram: an arrow names " + name + ", which is not in any package");
            }
        }
    }

    private static List<Param> params(String text) {
        List<Param> params = new ArrayList<>();
        // Split on commas that are not inside <...>
        for (String part : text.isBlank() ? new String[0] : text.split(",(?![^<]*>)")) {
            Matcher m = FIELD.matcher(part.strip());
            if (!m.matches()) {
                throw new IllegalArgumentException("Class diagram: write parameters as name: Type, not \"" + part + "\"");
            }
            params.add(new Param(m.group(1), m.group(2)));
        }
        return params;
    }

    private String java(Type type) {
        TreeSet<String> imports = new TreeSet<>();
        String body;
        if (type.kind.equals("interface")) {
            body = "public interface " + type.name + " {\n" + type.methods.stream().map(m -> {
                m.params.forEach(p -> resolve(p.type, m.generic, type, imports));
                resolve(m.returns, m.generic, type, imports);
                return "    " + (m.generic == null ? "" : m.generic + " ") + m.returns + " " + m.name + "(" + list(m.params) + ");\n";
            }).collect(Collectors.joining("\n")) + "}\n";
        } else if (type.kind.equals("enum")) {
            body = "public enum " + type.name + " {\n    " + String.join(",\n    ", type.constants) + "\n}\n";
        } else {
            type.fields.forEach(f -> resolve(f.type, null, type, imports));
            body = "public record " + type.name + "(" + list(type.fields) + ") {\n}\n";
        }
        return "package " + ROOT + "." + type.module + ";\n\n"
                + imports.stream().map(i -> "import " + i + ";\n").collect(Collectors.joining())
                + (imports.isEmpty() ? "" : "\n")
                + "/** Generated from blueprint/class-diagram/" + type.module + ".puml. Do not edit. */\n" + body;
    }

    private static String list(List<Param> params) {
        return params.stream().map(p -> p.type + " " + p.name).collect(Collectors.joining(", "));
    }

    private void resolve(String type, String generic, Type from, TreeSet<String> imports) {
        for (String word : type.split("\\W+")) {
            if (word.isEmpty() || PLAIN.contains(word) || ("<" + word + ">").equals(generic)) {
                continue;
            }
            if (JAVA.containsKey(word)) {
                imports.add(JAVA.get(word));
            } else if (types.containsKey(word)) {
                if (!types.get(word).module.equals(from.module)) {
                    imports.add(types.get(word).javaName());
                }
            } else {
                throw new IllegalArgumentException("Class diagram, " + from.name + ": unknown type " + word);
            }
        }
    }

    /** Arguments: the folder of class diagrams, the output folder. */
    public static void main(String[] args) throws IOException {
        ClassDiagram diagram = new ClassDiagram(Path.of(args[0]));
        for (Type type : diagram.types.values()) {
            boolean generated = type.kind.equals("interface") ? type.mark == null
                    : type.kind.equals("enum") || "record".equals(type.mark);
            if (generated) {
                Path file = Path.of(args[1], type.javaName().replace('.', '/') + ".java");
                Files.createDirectories(file.getParent());
                Files.writeString(file, diagram.java(type));
            }
        }
    }
}
