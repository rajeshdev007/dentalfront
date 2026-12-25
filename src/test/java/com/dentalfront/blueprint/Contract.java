package com.dentalfront.blueprint;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.dropwizard.jackson.Jackson;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.nio.file.Path;

/** Checks that an answer is one the contract lists, with exactly the fields it lists. */
final class Contract {
    private final JsonNode root;
    private final ObjectMapper json = Jackson.newObjectMapper().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    Contract(Path file) throws IOException {
        root = new ObjectMapper(new YAMLFactory()).readTree(file.toFile());
    }

    /** The operationId, which is also the name of the Java method. */
    String operation(String method, String path) {
        String id = root.path("paths").path(path).path(method.toLowerCase()).path("operationId").asText();
        assertTrue(!id.isEmpty(), "The contract has no " + method + " " + path);
        return id;
    }

    void check(String method, String path, int status, String body) throws Exception {
        JsonNode answer = root.path("paths").path(path).path(method.toLowerCase()).path("responses").path("" + status);
        assertTrue(answer.isObject(), "The contract has no " + status + " answer for " + method + " " + path);
        String ref = answer.at("/content/application~1json/schema/$ref").asText();
        Class<?> model = Class.forName("com.dentalfront.generated.model." + ref.substring(ref.lastIndexOf('/') + 1) + "Dto");
        var broken = validator.validate(json.readValue(body, model));
        assertTrue(broken.isEmpty(), "Answer breaks the contract: " + broken);
    }
}
