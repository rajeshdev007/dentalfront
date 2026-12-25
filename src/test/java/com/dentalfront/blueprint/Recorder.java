package com.dentalfront.blueprint;

import com.dentalfront.App;
import com.dentalfront.AppConfiguration;
import com.dentalfront.audit.AuditLog;
import com.dentalfront.platform.Transactions;
import io.dropwizard.core.setup.Environment;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/** The real application, with every wired class listened to. Records calls the way a diagram writes them. */
public class Recorder extends App {
    /** The calls inside a use case, and apart from them the calls of the check that comes before it. */
    static final List<String> CALLS = Collections.synchronizedList(new ArrayList<>());
    static final List<String> GUARD_CALLS = Collections.synchronizedList(new ArrayList<>());
    static final MovableClock CLOCK = new MovableClock();
    static volatile boolean auditFails;
    private static final ThreadLocal<Deque<String>> CALLERS = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<List<String>> LOG = ThreadLocal.withInitial(() -> CALLS);

    @Override
    public void run(AppConfiguration config, Environment env) throws IOException {
        super.run(config, env);
        env.jersey().register(new GuardFilter());
        env.jersey().register(new EntryFilter());
    }

    @Override
    protected Clock clock() {
        return CLOCK;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected <T> T wire(Class<T> type, T implementation) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            boolean transaction = type == Transactions.class;
            Deque<String> callers = CALLERS.get();
            LOG.get().add(transaction ? "BEGIN" : callers.peek() + " -> " + type.getSimpleName() + " : " + method.getName()
                    + "/" + (args == null ? 0 : args.length));
            if (type == AuditLog.class && auditFails) {
                throw new IllegalStateException("made-up audit failure");
            }
            if (!transaction) {
                callers.push(type.getSimpleName());
            }
            try {
                Object result = method.invoke(implementation, args);
                if (transaction) {
                    LOG.get().add("COMMIT");
                }
                return result;
            } catch (InvocationTargetException e) {
                throw e.getCause();
            } finally {
                if (!transaction) {
                    callers.pop();
                }
            }
        });
    }

    /** Real time, plus the time a scenario says has passed. */
    static class MovableClock extends Clock {
        private volatile Duration passed = Duration.ZERO;

        void pass(Duration more) {
            passed = passed.plus(more);
        }

        @Override
        public Instant instant() {
            return Instant.now().plus(passed);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }
    }

    /** Runs just before the sign-in check, so that its calls are kept apart. */
    @Priority(Priorities.AUTHENTICATION - 1)
    static class GuardFilter implements ContainerRequestFilter {
        @Override
        public void filter(ContainerRequestContext request) {
            LOG.set(GUARD_CALLS);
            CALLERS.get().clear();
            CALLERS.get().push("AuthFilter");
        }
    }

    /** Notes which resource a web request reached. */
    static class EntryFilter implements ContainerRequestFilter {
        @Context
        private ResourceInfo resource;

        @Override
        public void filter(ContainerRequestContext request) {
            String name = resource.getResourceClass().getSimpleName();
            LOG.set(CALLS);
            CALLERS.get().clear();
            CALLERS.get().push(name);
            CALLS.add("WebApp -> " + name + " : " + request.getMethod() + " /" + request.getUriInfo().getPath());
        }
    }
}
