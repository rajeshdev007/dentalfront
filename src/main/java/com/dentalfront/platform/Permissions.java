package com.dentalfront.platform;

import com.dentalfront.identity.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Set;

/** What the blueprint's permissions.yaml says. Anything it does not list is refused. */
public record Permissions(Map<String, Set<Role>> roles, Map<String, String> requests) {
    public static final String PUBLIC = "PUBLIC";
    public static final String SIGNED_IN = "SIGNED_IN";

    public static Permissions read() throws IOException {
        try (InputStream file = Permissions.class.getResourceAsStream("/permissions.yaml")) {
            return new ObjectMapper(new YAMLFactory()).readValue(file, Permissions.class);
        }
    }

    public String neededFor(String operationId) {
        String needed = requests.get(operationId);
        if (needed == null) {
            throw new IllegalStateException("permissions.yaml does not list " + operationId);
        }
        return needed;
    }

    public boolean allows(Role role, String permission) {
        return permission.equals(SIGNED_IN) || roles.getOrDefault(permission, Set.of()).contains(role);
    }
}
