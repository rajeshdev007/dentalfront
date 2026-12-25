package com.dentalfront.patients;

import com.dentalfront.platform.RequestContext;
import java.util.UUID;
import org.jdbi.v3.core.Jdbi;

public class JdbiLocationRepository implements LocationRepository {
    private final Jdbi jdbi;

    public JdbiLocationRepository(Jdbi jdbi) {
        this.jdbi = jdbi;
    }

    @Override
    public boolean exists(RequestContext ctx, UUID locationId) {
        return jdbi.withHandle(h -> h
                .select("SELECT COUNT(*) FROM location WHERE practice_id = ? AND id = ?", ctx.practiceId(), locationId)
                .mapTo(Integer.class).one()) > 0;
    }
}
