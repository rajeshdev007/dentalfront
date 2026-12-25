package com.dentalfront.audit;

import com.dentalfront.platform.RequestContext;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jdbi.v3.core.Jdbi;

public class JdbiAuditLog implements AuditLog {
    private final Jdbi jdbi;
    private final Clock clock;

    public JdbiAuditLog(Jdbi jdbi, Clock clock) {
        this.jdbi = jdbi;
        this.clock = clock;
    }

    @Override
    public void record(RequestContext ctx, String event, UUID subjectId) {
        jdbi.useHandle(h -> h.execute(
                "INSERT INTO audit_entry (id, practice_id, user_id, event, subject_id, at) VALUES (?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), ctx.practiceId(), ctx.userId(), event, subjectId, OffsetDateTime.now(clock)));
    }

    @Override
    public void recordSignIn(UUID practiceId, String email, String event) {
        jdbi.useHandle(h -> h.execute("INSERT INTO sign_in_entry (id, practice_id, email, event, at) VALUES (?, ?, LOWER(?), ?, ?)",
                UUID.randomUUID(), practiceId, email, event, OffsetDateTime.now(clock)));
    }
}
