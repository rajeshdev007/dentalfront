package com.dentalfront.blueprint;

import com.dentalfront.App;
import com.dentalfront.AppConfiguration;
import com.dentalfront.audit.AuditLog;
import com.dentalfront.platform.Transactions;
import io.dropwizard.core.setup.Environment;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/** The real application, with every wired class listened to. Records calls the way a diagram writes them. */
public class Recorder extends App {
    static final List<String> CALLS = Collections.synchronizedList(new ArrayList<>());
    static volatile boolean auditFails;
    private static final ThreadLocal<Deque<String>> CALLERS = ThreadLocal.withInitial(ArrayDeque::new);

    @Override
    public void run(AppConfiguration config, Environment env) throws IOException {
        super.run(config, env);
        env.jersey().register(new EntryFilter());
    }

    @Override
    @SuppressWarnings("unchecked")
    protected <T> T wire(Class<T> type, T implementation) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            boolean transaction = type == Transactions.class;
            Deque<String> callers = CALLERS.get();
            CALLS.add(transaction ? "BEGIN" : callers.peek() + " -> " + type.getSimpleName() + " : " + method.getName()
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
                    CALLS.add("COMMIT");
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

    /** Notes which resource a web request reached. */
    static class EntryFilter implements ContainerRequestFilter {
        @Context
        private ResourceInfo resource;

        @Override
        public void filter(ContainerRequestContext request) {
            String name = resource.getResourceClass().getSimpleName();
            CALLERS.get().clear();
            CALLERS.get().push(name);
            CALLS.add("WebApp -> " + name + " : " + request.getMethod() + " /" + request.getUriInfo().getPath());
        }
    }
}
