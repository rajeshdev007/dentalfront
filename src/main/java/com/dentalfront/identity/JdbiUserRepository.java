package com.dentalfront.identity;

import com.dentalfront.platform.RequestContext;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jdbi.v3.core.Jdbi;

/** Emails are saved in small letters and compared that way. */
public class JdbiUserRepository implements UserRepository {
    private static final int FAILURE_LIMIT = 5;
    private static final Duration LOCK = Duration.ofMinutes(15);

    private final Jdbi jdbi;
    private final Clock clock;

    public JdbiUserRepository(Jdbi jdbi, Clock clock) {
        this.jdbi = jdbi;
        this.clock = clock;
    }

    @Override
    public Optional<StoredUser> findByEmail(String email) {
        return find("email = LOWER(?)", email);
    }

    /** While locked nothing changes, so nobody can keep a login locked. The first failure after a lock starts a new count. */
    @Override
    public void countFailure(String email) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbi.useHandle(h -> h.execute("UPDATE app_user SET"
                + " failures = CASE WHEN locked_until IS NULL THEN failures + 1 ELSE 1 END,"
                + " locked_until = CASE WHEN locked_until IS NULL AND failures + 1 >= ? THEN CAST(? AS TIMESTAMP WITH TIME ZONE) END"
                + " WHERE email = LOWER(?) AND (locked_until IS NULL OR locked_until <= ?)", FAILURE_LIMIT, now.plus(LOCK), email, now));
    }

    @Override
    public void clearFailures(String email) {
        jdbi.useHandle(h -> h.execute("UPDATE app_user SET failures = 0, locked_until = NULL WHERE email = LOWER(?)", email));
    }

    /** Replaces an earlier invitation of this practice that was never accepted. */
    @Override
    public void insertInvited(RequestContext ctx, UUID userId, NewUser newUser, String linkHash, String codeSecret) {
        jdbi.useHandle(h -> {
            h.execute("DELETE FROM app_user WHERE practice_id = ? AND email = LOWER(?) AND password_hash IS NULL",
                    ctx.practiceId(), newUser.email());
            h.execute("INSERT INTO app_user (practice_id, id, name, email, role, code_secret, link_hash, invited_at, failures)"
                            + " VALUES (?, ?, ?, LOWER(?), ?, ?, ?, ?, 0)",
                    ctx.practiceId(), userId, newUser.name(), newUser.email(), newUser.role().name(), codeSecret, linkHash,
                    OffsetDateTime.now(clock));
        });
    }

    @Override
    public Optional<StoredUser> findInvited(String linkHash) {
        return find("link_hash = ? AND password_hash IS NULL", linkHash);
    }

    @Override
    public void activate(UUID userId, String passwordHash) {
        int changed = jdbi.withHandle(h -> h.execute(
                "UPDATE app_user SET password_hash = ?, link_hash = NULL WHERE id = ? AND password_hash IS NULL", passwordHash, userId));
        if (changed != 1) {
            throw new IllegalStateException("The invitation was accepted twice at the same time");
        }
    }

    private Optional<StoredUser> find(String condition, String value) {
        return jdbi.withHandle(h -> h.select("SELECT practice_id, id, name, email, role, password_hash, code_secret, locked_until, invited_at"
                        + " FROM app_user WHERE " + condition, value)
                .map((row, c) -> new StoredUser(row.getObject("id", UUID.class), row.getObject("practice_id", UUID.class),
                        row.getString("name"), row.getString("email"), Role.valueOf(row.getString("role")),
                        row.getString("password_hash"), row.getString("code_secret"),
                        row.getObject("locked_until", OffsetDateTime.class), row.getObject("invited_at", OffsetDateTime.class)))
                .findOne());
    }
}
