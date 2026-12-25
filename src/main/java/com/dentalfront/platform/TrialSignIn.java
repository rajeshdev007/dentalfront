package com.dentalfront.platform;

import com.dentalfront.generated.model.ErrorCodeDto;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.SecurityContext;
import java.security.Principal;
import java.util.Map;

/** Stand-in for the real sign-in (SD-0.1, SD-1.1), for made-up data only. */
@Priority(Priorities.AUTHENTICATION)
public class TrialSignIn implements ContainerRequestFilter {
    private final Map<String, RequestContext> tokens;

    public TrialSignIn(Map<String, RequestContext> tokens) {
        this.tokens = tokens;
    }

    @Override
    public void filter(ContainerRequestContext request) {
        String header = request.getHeaderString("Authorization");
        RequestContext ctx = header == null ? null : tokens.get(header.replaceFirst("^Bearer ", ""));
        if (ctx == null) {
            request.abortWith(ProblemMapper.problem(401, ErrorCodeDto.LOCKED, "Please sign in"));
            return;
        }
        request.setSecurityContext(new SecurityContext() {
            @Override
            public Principal getUserPrincipal() {
                return new SignedInUser(ctx);
            }

            @Override
            public boolean isUserInRole(String role) {
                return false;
            }

            @Override
            public boolean isSecure() {
                return request.getSecurityContext().isSecure();
            }

            @Override
            public String getAuthenticationScheme() {
                return "Bearer";
            }
        });
    }
}
