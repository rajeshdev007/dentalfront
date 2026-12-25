package com.dentalfront.platform;

import java.util.function.Supplier;
import org.jdbi.v3.core.Jdbi;

public class JdbiTransactions implements Transactions {
    private final Jdbi jdbi;

    public JdbiTransactions(Jdbi jdbi) {
        this.jdbi = jdbi;
    }

    /** Repositories called inside join this transaction, because Jdbi reuses the thread's handle. */
    @Override
    public <T> T inOne(Supplier<T> work) {
        return jdbi.inTransaction(handle -> work.get());
    }
}
