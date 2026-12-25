package com.dentalfront.platform;

import java.security.Principal;

/** Carries the request context from the sign-in to the resource. */
public record SignedInUser(RequestContext ctx) implements Principal {
    @Override
    public String getName() {
        return ctx.userId().toString();
    }
}
