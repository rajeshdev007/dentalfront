package com.dentalfront.identity;

import com.dentalfront.audit.AuditLog;
import com.dentalfront.generated.model.ErrorCodeDto;
import com.dentalfront.platform.Passwords;
import com.dentalfront.platform.PhoneCodes;
import com.dentalfront.platform.ProblemException;
import com.dentalfront.platform.RequestContext;
import com.dentalfront.platform.Secrets;
import com.dentalfront.platform.Transactions;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

public class DefaultSessionService implements SessionService {
    private static final Duration CODE_LIMIT = Duration.ofMinutes(10);

    private final UserRepository users;
    private final AuditLog audit;
    private final SessionRepository sessions;
    private final Transactions transactions;
    private final Clock clock;

    public DefaultSessionService(UserRepository users, AuditLog audit, SessionRepository sessions,
            Transactions transactions, Clock clock) {
        this.users = users;
        this.audit = audit;
        this.sessions = sessions;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Override
    public Session start(String email, String password) {
        StoredUser user = users.findByEmail(email).orElse(null);
        boolean right = Passwords.matches(password, user == null ? null : user.passwordHash());
        if (!right || isLocked(user.lockedUntil())) {
            recordFailure(user == null ? null : user.practiceId(), email, "SIGN_IN_FAILED");
            throw new ProblemException(401, ErrorCodeDto.SIGN_IN_FAILED, "The email or password is not right");
        }
        String token = Secrets.random();
        sessions.insertPending(user.id(), token);
        return new Session(SessionState.CODE_NEEDED, null, null, token);
    }

    @Override
    public Session confirm(String token, String code) {
        OffsetDateTime oldest = OffsetDateTime.now(clock).minus(CODE_LIMIT);
        PendingSession pending = sessions.findPending(token)
                .filter(session -> session.startedAt().isAfter(oldest))
                .orElseThrow(() -> new ProblemException(401, ErrorCodeDto.SIGN_IN_FAILED, "Please enter your password again"));
        boolean right = PhoneCodes.matches(code, pending.codeSecret(), clock.instant());
        if (!right || isLocked(pending.lockedUntil())) {
            recordFailure(pending.practiceId(), pending.email(), "CODE_FAILED");
            throw new ProblemException(401, ErrorCodeDto.CODE_FAILED, "The code is not right");
        }
        return transactions.inOne(() -> {
            sessions.activate(token);
            users.clearFailures(pending.email());
            audit.recordSignIn(pending.practiceId(), pending.email(), "SIGNED_IN");
            return new Session(SessionState.ACTIVE, pending.name(), pending.role(), token);
        });
    }

    @Override
    public Session end(RequestContext ctx, String token) {
        return transactions.inOne(() -> {
            sessions.end(token);
            audit.record(ctx, "SIGNED_OUT", ctx.userId());
            return new Session(SessionState.ENDED, null, null, null);
        });
    }

    private boolean isLocked(OffsetDateTime lockedUntil) {
        return lockedUntil != null && lockedUntil.isAfter(OffsetDateTime.now(clock));
    }

    private void recordFailure(UUID practiceId, String email, String event) {
        transactions.inOne(() -> {
            users.countFailure(email);
            audit.recordSignIn(practiceId, email, event);
            return null;
        });
    }
}
