package com.dentalfront.patients;

import com.dentalfront.generated.model.NewPatient;
import com.dentalfront.generated.model.Payer;
import com.dentalfront.platform.RequestContext;
import java.time.LocalDate;
import java.util.UUID;
import org.jdbi.v3.core.Jdbi;

public class JdbiPatientRepository implements PatientRepository {
    private final Jdbi jdbi;

    public JdbiPatientRepository(Jdbi jdbi) {
        this.jdbi = jdbi;
    }

    @Override
    public boolean hasLookalike(RequestContext ctx, String name, LocalDate birthDate) {
        return jdbi.withHandle(h -> h
                .select("SELECT COUNT(*) FROM patient WHERE practice_id = ? AND LOWER(name) = LOWER(?) AND birth_date = ?",
                        ctx.practiceId(), name.strip(), birthDate)
                .mapTo(Integer.class).one()) > 0;
    }

    @Override
    public void insert(RequestContext ctx, UUID patientId, NewPatient p) {
        jdbi.useHandle(h -> h.execute(
                "INSERT INTO patient (practice_id, id, name, birth_date, first_service_date) VALUES (?, ?, ?, ?, ?)",
                ctx.practiceId(), patientId, p.getName().strip(), p.getBirthDate(), p.getFirstServiceDate()));
    }

    @Override
    public void insertPatientLocation(RequestContext ctx, UUID patientId, UUID locationId, LocalDate from) {
        jdbi.useHandle(h -> h.execute(
                "INSERT INTO patient_location (practice_id, patient_id, location_id, from_date) VALUES (?, ?, ?, ?)",
                ctx.practiceId(), patientId, locationId, from));
    }

    @Override
    public void insertCoverage(RequestContext ctx, UUID patientId, Payer payer, String memberId) {
        jdbi.useHandle(h -> h.execute(
                "INSERT INTO coverage (practice_id, patient_id, payer, member_id) VALUES (?, ?, ?, ?)",
                ctx.practiceId(), patientId, payer.name(), memberId));
    }
}
