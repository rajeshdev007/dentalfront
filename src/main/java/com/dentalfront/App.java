package com.dentalfront;

import com.dentalfront.audit.AuditLog;
import com.dentalfront.audit.JdbiAuditLog;
import com.dentalfront.patients.DefaultPatientService;
import com.dentalfront.patients.JdbiLocationRepository;
import com.dentalfront.patients.JdbiPatientRepository;
import com.dentalfront.patients.LocationRepository;
import com.dentalfront.patients.PatientRepository;
import com.dentalfront.patients.PatientResource;
import com.dentalfront.patients.PatientService;
import com.dentalfront.platform.CreatedStatusFilter;
import com.dentalfront.platform.InvalidRequestMappers;
import com.dentalfront.platform.JdbiTransactions;
import com.dentalfront.platform.ProblemMapper;
import com.dentalfront.platform.RequestContext;
import com.dentalfront.platform.Transactions;
import com.dentalfront.platform.TrialSignIn;
import io.dropwizard.core.Application;
import io.dropwizard.core.setup.Environment;
import io.dropwizard.jdbi3.JdbiFactory;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.glassfish.jersey.internal.inject.AbstractBinder;
import org.jdbi.v3.core.Jdbi;

public class App extends Application<AppConfiguration> {
    public static final UUID TRIAL_PRACTICE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    public static final String TRIAL_TOKEN = "made-up-token";

    public static void main(String[] args) throws Exception {
        new App().run(args);
    }

    @Override
    public void run(AppConfiguration config, Environment env) throws IOException {
        Jdbi jdbi = new JdbiFactory().build(env, config.database(), "database");
        try (InputStream schema = App.class.getResourceAsStream("/schema.sql")) {
            String sql = new String(schema.readAllBytes(), StandardCharsets.UTF_8);
            jdbi.useHandle(h -> h.createScript(sql).execute());
        }
        LocationRepository locations = wire(LocationRepository.class, new JdbiLocationRepository(jdbi));
        PatientRepository patients = wire(PatientRepository.class, new JdbiPatientRepository(jdbi));
        AuditLog audit = wire(AuditLog.class, new JdbiAuditLog(jdbi, Clock.systemUTC()));
        Transactions transactions = wire(Transactions.class, new JdbiTransactions(jdbi));
        PatientService service = wire(PatientService.class,
                new DefaultPatientService(locations, patients, audit, transactions));

        env.jersey().register(new TrialSignIn(Map.of(TRIAL_TOKEN,
                new RequestContext(UUID.fromString("00000000-0000-0000-0000-0000000000b1"), TRIAL_PRACTICE))));
        env.jersey().register(new CreatedStatusFilter());
        env.jersey().register(new ProblemMapper());
        env.jersey().register(new InvalidRequestMappers.MissingField());
        env.jersey().register(new InvalidRequestMappers.UnreadableJson());
        env.jersey().register(new AbstractBinder() {
            @Override
            protected void configure() {
                bind(service).to(PatientService.class);
            }
        });
        env.jersey().register(PatientResource.class);
    }

    /** Every class in a flow is wired through here, so the flow check can listen to the calls. */
    protected <T> T wire(Class<T> type, T implementation) {
        return implementation;
    }
}
