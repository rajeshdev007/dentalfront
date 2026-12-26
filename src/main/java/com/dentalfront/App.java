package com.dentalfront;

import com.dentalfront.audit.AuditLog;
import com.dentalfront.audit.JdbiAuditLog;
import com.dentalfront.identity.DefaultRequestGuard;
import com.dentalfront.identity.DefaultSessionService;
import com.dentalfront.identity.DefaultUserService;
import com.dentalfront.identity.InvitationResource;
import com.dentalfront.identity.JdbiSessionRepository;
import com.dentalfront.identity.JdbiUserRepository;
import com.dentalfront.identity.RequestGuard;
import com.dentalfront.identity.SessionRepository;
import com.dentalfront.identity.SessionResource;
import com.dentalfront.identity.SessionService;
import com.dentalfront.identity.UserRepository;
import com.dentalfront.identity.UserResource;
import com.dentalfront.identity.UserService;
import com.dentalfront.patients.DefaultPatientService;
import com.dentalfront.patients.JdbiLocationRepository;
import com.dentalfront.patients.JdbiPatientRepository;
import com.dentalfront.patients.LocationRepository;
import com.dentalfront.patients.PatientRepository;
import com.dentalfront.patients.PatientResource;
import com.dentalfront.patients.PatientService;
import com.dentalfront.platform.AuthFilter;
import com.dentalfront.platform.CreatedStatusFilter;
import com.dentalfront.platform.InvalidRequestMappers;
import com.dentalfront.platform.JdbiTransactions;
import com.dentalfront.platform.Permissions;
import com.dentalfront.platform.ProblemMapper;
import com.dentalfront.platform.SessionCookie;
import com.dentalfront.platform.Transactions;
import io.dropwizard.configuration.EnvironmentVariableSubstitutor;
import io.dropwizard.configuration.SubstitutingSourceProvider;
import io.dropwizard.core.Application;
import io.dropwizard.core.setup.Bootstrap;
import io.dropwizard.core.setup.Environment;
import io.dropwizard.jdbi3.JdbiFactory;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.glassfish.jersey.internal.inject.AbstractBinder;
import org.jdbi.v3.core.Jdbi;

public class App extends Application<AppConfiguration> {
    public static void main(String[] args) throws Exception {
        new App().run(args);
    }

    /** Lets a configuration file name its passwords as ${NAME}, so that they are never written in it. */
    @Override
    public void initialize(Bootstrap<AppConfiguration> bootstrap) {
        bootstrap.setConfigurationSourceProvider(new SubstitutingSourceProvider(
                bootstrap.getConfigurationSourceProvider(), new EnvironmentVariableSubstitutor()));
    }

    @Override
    public void run(AppConfiguration config, Environment env) throws IOException {
        Jdbi jdbi = new JdbiFactory().build(env, config.database(), "database");
        try (InputStream schema = App.class.getResourceAsStream("/schema.sql")) {
            String sql = new String(schema.readAllBytes(), StandardCharsets.UTF_8);
            jdbi.useHandle(h -> h.createScript(sql).execute());
        }
        Clock clock = clock();
        Permissions permissions = Permissions.read();
        Transactions transactions = wire(Transactions.class, new JdbiTransactions(jdbi));
        AuditLog audit = wire(AuditLog.class, new JdbiAuditLog(jdbi, clock));

        SessionRepository sessions = wire(SessionRepository.class, new JdbiSessionRepository(jdbi, clock));
        UserRepository users = wire(UserRepository.class, new JdbiUserRepository(jdbi, clock));
        RequestGuard guard = wire(RequestGuard.class, new DefaultRequestGuard(sessions, audit, permissions, clock));
        SessionService sessionService = wire(SessionService.class,
                new DefaultSessionService(users, audit, sessions, transactions, clock));
        UserService userService = wire(UserService.class, new DefaultUserService(users, audit, transactions, clock));

        LocationRepository locations = wire(LocationRepository.class, new JdbiLocationRepository(jdbi));
        PatientRepository patients = wire(PatientRepository.class, new JdbiPatientRepository(jdbi));
        PatientService patientService = wire(PatientService.class,
                new DefaultPatientService(locations, patients, audit, transactions));

        env.jersey().register(AuthFilter.class);
        env.jersey().register(new CreatedStatusFilter());
        env.jersey().register(new ProblemMapper());
        env.jersey().register(new InvalidRequestMappers.MissingField());
        env.jersey().register(new InvalidRequestMappers.UnreadableJson());
        env.jersey().register(new AbstractBinder() {
            @Override
            protected void configure() {
                bind(permissions).to(Permissions.class);
                bind(new SessionCookie(config.secureCookies())).to(SessionCookie.class);
                bind(guard).to(RequestGuard.class);
                bind(sessionService).to(SessionService.class);
                bind(userService).to(UserService.class);
                bind(patientService).to(PatientService.class);
            }
        });
        env.jersey().register(SessionResource.class);
        env.jersey().register(UserResource.class);
        env.jersey().register(InvitationResource.class);
        env.jersey().register(PatientResource.class);
    }

    /** The one source of time, so that the scenarios can let time pass. */
    protected Clock clock() {
        return Clock.systemUTC();
    }

    /** Every class in a flow is wired through here, so the flow check can listen to the calls. */
    protected <T> T wire(Class<T> type, T implementation) {
        return implementation;
    }
}
