package com.dentalfront.identity;

import com.dentalfront.audit.AuditLog;
import com.dentalfront.generated.model.ErrorCodeDto;
import com.dentalfront.platform.Permissions;
import com.dentalfront.platform.ProblemException;
import com.dentalfront.platform.RequestContext;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;

public class DefaultRequestGuard implements RequestGuard {
    private static final Duration IDLE_LIMIT = Duration.ofMinutes(15);

    private final SessionRepository sessions;
    private final AuditLog audit;
    private final Permissions permissions;
    private final Clock clock;

    public DefaultRequestGuard(SessionRepository sessions, AuditLog audit, Permissions permissions, Clock clock) {
        this.sessions = sessions;
        this.audit = audit;
        this.permissions = permissions;
        this.clock = clock;
    }

    @Override
    public RequestContext check(String token, String permission) {
        OffsetDateTime oldest = OffsetDateTime.now(clock).minus(IDLE_LIMIT);
        RequestContext ctx = sessions.findActive(token)
                .filter(session -> session.lastUsedAt().isAfter(oldest))
                .orElseThrow(() -> new ProblemException(401, ErrorCodeDto.LOCKED, "Please sign in"))
                .ctx();
        if (!permissions.allows(ctx.role(), permission)) {
            audit.record(ctx, "ACCESS_DENIED", ctx.userId());
            throw new ProblemException(403, ErrorCodeDto.NOT_ALLOWED, "You don't have access to this");
        }
        sessions.touch(token);
        return ctx;
    }
}
