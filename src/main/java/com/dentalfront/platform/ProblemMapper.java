package com.dentalfront.platform;

import com.dentalfront.generated.model.Problem;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Turns every error into the contract's Problem, without leaking request data into logs or answers. */
public class ProblemMapper implements ExceptionMapper<Throwable> {
    private static final Logger LOG = LoggerFactory.getLogger(ProblemMapper.class);

    @Override
    public Response toResponse(Throwable error) {
        if (error instanceof ProblemException p) {
            return problem(p.status(), p.code(), p.getMessage());
        }
        if (error instanceof WebApplicationException w) {
            return w.getResponse();
        }
        LOG.error("Request failed: {} at {}", error.getClass().getName(), error.getStackTrace().length > 0 ? error.getStackTrace()[0] : "unknown");
        return problem(500, "FAILED", "Something went wrong and nothing was saved");
    }

    public static Response problem(int status, String code, String message) {
        return Response.status(status)
                .type(MediaType.APPLICATION_JSON_TYPE)
                .entity(new Problem().code(code).message(message))
                .build();
    }
}
