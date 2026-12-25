package com.dentalfront.platform;

import com.dentalfront.generated.model.ErrorCodeDto;
import com.fasterxml.jackson.core.JsonProcessingException;
import io.dropwizard.jersey.validation.JerseyViolationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;

/** Requests that break the contract. These need their own mappers because Jersey picks the most specific one. */
public final class InvalidRequestMappers {
    private InvalidRequestMappers() {
    }

    public static class MissingField implements ExceptionMapper<JerseyViolationException> {
        @Override
        public Response toResponse(JerseyViolationException error) {
            return invalid();
        }
    }

    public static class UnreadableJson implements ExceptionMapper<JsonProcessingException> {
        @Override
        public Response toResponse(JsonProcessingException error) {
            return invalid();
        }
    }

    private static Response invalid() {
        return ProblemMapper.problem(422, ErrorCodeDto.INVALID_REQUEST, "A required field is missing or not valid");
    }
}
