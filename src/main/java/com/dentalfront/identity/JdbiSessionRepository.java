package com.dentalfront.identity;

import com.dentalfront.platform.RequestContext;
import com.dentalfront.platform.Secrets;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jdbi.v3.core.Jdbi;

/** Saves only the hash of a session's token, so that the database does not let anyone in. */
public class JdbiSessionRepository implements SessionRepository {
    private final Jdbi jdbi;
    private final Clock clock;

    public JdbiSessionRepository(Jdbi jdbi, Clock clock) {
        this.jdbi = jdbi;
        this.clock = clock;
    }

    @Override
    public Optional<ActiveSession> findActive(String token) {
        return jdbi.withHandle(h -> h.select("SELECT u.id, u.practice_id, u.role, s.last_used_at FROM app_session s"
                        + " JOIN app_user u ON u.practice_id = s.practice_id AND u.id = s.user_id"
                        + " WHERE s.token_hash = ? AND s.state = 'ACTIVE'", Secrets.hash(token))
                .map((row, c) -> new ActiveSession(
                        new RequestContext(row.getObject("id", UUID.class), row.getObject("practice_id", UUID.class),
                                Role.valueOf(row.getString("role"))),
                        row.getObject("last_used_at", OffsetDateTime.class)))
                .findOne());
    }

    @Override
    public void touch(String token) {
        jdbi.useHandle(h -> h.execute("UPDATE app_session SET last_used_at = ? WHERE token_hash = ?",
                OffsetDateTime.now(clock), Secrets.hash(token)));
    }

    @Override
    public void insertPending(UUID userId, String token) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbi.useHandle(h -> h.execute("INSERT INTO app_session (token_hash, practice_id, user_id, state, started_at, last_used_at)"
                + " SELECT ?, practice_id, id, 'CODE_NEEDED', ?, ? FROM app_user WHERE id = ?", Secrets.hash(token), now, now, userId));
    }

    @Override
    public Optional<PendingSession> findPending(String token) {
        return jdbi.withHandle(h -> h.select("SELECT u.practice_id, u.email, u.name, u.role, u.code_secret, u.locked_until, s.started_at"
                        + " FROM app_session s JOIN app_user u ON u.practice_id = s.practice_id AND u.id = s.user_id"
                        + " WHERE s.token_hash = ? AND s.state = 'CODE_NEEDED'", Secrets.hash(token))
                .map((row, c) -> new PendingSession(row.getObject("practice_id", UUID.class), row.getString("email"),
                        row.getString("name"), Role.valueOf(row.getString("role")), row.getString("code_secret"),
                        row.getObject("locked_until", OffsetDateTime.class), row.getObject("started_at", OffsetDateTime.class)))
                .findOne());
    }

    @Override
    public void activate(String token) {
        jdbi.useHandle(h -> h.execute("UPDATE app_session SET state = 'ACTIVE', last_used_at = ? WHERE token_hash = ?",
                OffsetDateTime.now(clock), Secrets.hash(token)));
    }

    @Override
    public void end(String token) {
        jdbi.useHandle(h -> h.execute("DELETE FROM app_session WHERE token_hash = ?", Secrets.hash(token)));
    }
}
