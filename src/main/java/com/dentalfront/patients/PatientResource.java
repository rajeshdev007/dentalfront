package com.dentalfront.patients;

import com.dentalfront.generated.api.PatientsApi;
import com.dentalfront.generated.model.NewPatient;
import com.dentalfront.generated.model.Patient;
import com.dentalfront.platform.SignedInUser;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.SecurityContext;

/** Implements the generated interface, so it cannot compile if it drifts from the contract. */
public class PatientResource implements PatientsApi {
    private final PatientService service;
    private final SecurityContext security;

    @Inject
    public PatientResource(PatientService service, @Context SecurityContext security) {
        this.service = service;
        this.security = security;
    }

    @Override
    public Patient addPatient(NewPatient newPatient) {
        return service.register(((SignedInUser) security.getUserPrincipal()).ctx(), newPatient);
    }
}
