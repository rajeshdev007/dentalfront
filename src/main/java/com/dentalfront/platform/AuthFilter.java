package com.dentalfront.platform;

import com.dentalfront.identity.RequestGuard;
import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotAllowedException;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.SecurityContext;
import java.security.Principal;

/** Asks the guard about every request that permissions.yaml does not call public. */
@Priority(Priorities.AUTHENTICATION)
public class AuthFilter implements ContainerRequestFilter {
    private final RequestGuard guard;
    private final Permissions permissions;

    @Context
    private ResourceInfo resource;

    @Inject
    public AuthFilter(RequestGuard guard, Permissions permissions) {
        this.guard = guard;
        this.permissions = permissions;
    }

    @Override
    public void filter(ContainerRequestContext request) {
        if (request.getMethod().equals("OPTIONS")) { // added by Jersey, not by the API spec
            throw new NotAllowedException("GET, POST, PUT, DELETE");
        }
        String permission = permissions.neededFor(resource.getResourceMethod().getName());
        if (permission.equals(Permissions.PUBLIC)) {
            return;
        }
        SignedInUser user = new SignedInUser(guard.check(SessionCookie.read(request.getCookies()), permission));
        boolean secure = request.getSecurityContext().isSecure();
        request.setSecurityContext(new SecurityContext() {
            @Override
            public Principal getUserPrincipal() {
                return user;
            }

            @Override
            public boolean isUserInRole(String role) {
                return user.ctx().role().name().equals(role);
            }

            @Override
            public boolean isSecure() {
                return secure;
            }

            @Override
            public String getAuthenticationScheme() {
                return "session";
            }
        });
    }
}
