package com.dentalfront.patients;

import com.dentalfront.audit.AuditLog;
import com.dentalfront.generated.model.NewPatient;
import com.dentalfront.generated.model.Patient;
import com.dentalfront.platform.ProblemException;
import com.dentalfront.platform.RequestContext;
import com.dentalfront.platform.Transactions;
import java.util.UUID;

/** Follows blueprint/use-cases/add-nursing-home-resident.md. */
public class DefaultPatientService implements PatientService {
    private final LocationRepository locations;
    private final PatientRepository patients;
    private final AuditLog audit;
    private final Transactions transactions;

    public DefaultPatientService(LocationRepository locations, PatientRepository patients, AuditLog audit,
            Transactions transactions) {
        this.locations = locations;
        this.patients = patients;
        this.audit = audit;
        this.transactions = transactions;
    }

    @Override
    public Patient register(RequestContext ctx, NewPatient p) {
        if (!locations.exists(ctx, p.getLocationId())) {
            throw new ProblemException(422, "INVALID_PATIENT", "Choose a nursing home from the list");
        }
        if (patients.hasLookalike(ctx, p.getName(), p.getBirthDate()) && !Boolean.TRUE.equals(p.getConfirmedNew())) {
            throw new ProblemException(409, "POSSIBLE_DUPLICATE", "A patient with this name and birth date exists");
        }
        UUID patientId = UUID.randomUUID();
        return transactions.inOne(() -> {
            patients.insert(ctx, patientId, p);
            patients.insertResidency(ctx, patientId, p.getLocationId(), p.getResidentFrom());
            patients.insertCoverage(ctx, patientId, p.getPayer(), p.getMemberId());
            audit.record(ctx, "PATIENT_ADDED", patientId);
            return new Patient().id(patientId).name(p.getName().strip()).birthDate(p.getBirthDate())
                    .locationId(p.getLocationId()).residentFrom(p.getResidentFrom());
        });
    }
}
