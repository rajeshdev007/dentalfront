package com.dentalfront.identity;

import com.dentalfront.generated.api.SessionsApi;
import com.dentalfront.generated.model.RoleDto;
import com.dentalfront.generated.model.SessionDto;
import com.dentalfront.generated.model.SessionStateDto;
import com.dentalfront.generated.model.SignInCodeDto;
import com.dentalfront.generated.model.SignInDto;
import com.dentalfront.platform.SessionCookie;
import com.dentalfront.platform.SignedInUser;
import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.SecurityContext;

/** Translates between the API data and the internal data. The token travels only in the cookie, never in the answer. */
public class SessionResource implements SessionsApi {
    private final SessionService service;
    private final SessionCookie cookie;
    private final HttpHeaders headers;
    private final HttpServletResponse response;
    private final SecurityContext security;

    @Inject
    public SessionResource(SessionService service, SessionCookie cookie, @Context HttpHeaders headers,
            @Context HttpServletResponse response, @Context SecurityContext security) {
        this.service = service;
        this.cookie = cookie;
        this.headers = headers;
        this.response = response;
        this.security = security;
    }

    @Override
    public SessionDto startSignIn(SignInDto dto) {
        Session session = service.start(dto.getEmail(), dto.getPassword());
        cookie.give(response, session.token());
        return toDto(session);
    }

    @Override
    public SessionDto confirmCode(SignInCodeDto dto) {
        return toDto(service.confirm(token(), dto.getCode()));
    }

    @Override
    public SessionDto signOut() {
        Session session = service.end(((SignedInUser) security.getUserPrincipal()).ctx(), token());
        cookie.remove(response);
        return toDto(session);
    }

    private String token() {
        return SessionCookie.read(headers.getCookies());
    }

    private static SessionDto toDto(Session session) {
        return new SessionDto().state(SessionStateDto.valueOf(session.state().name())).name(session.name())
                .role(session.role() == null ? null : RoleDto.valueOf(session.role().name()));
    }
}
