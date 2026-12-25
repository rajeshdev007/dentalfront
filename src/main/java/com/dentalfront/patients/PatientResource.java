package com.dentalfront.patients;

import com.dentalfront.generated.api.PatientsApi;
import com.dentalfront.generated.model.NewPatientDto;
import com.dentalfront.generated.model.PatientDto;
import com.dentalfront.platform.SignedInUser;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.SecurityContext;

/** Translates between the API data and the internal data, and holds no other logic. */
public class PatientResource implements PatientsApi {
    private final PatientService service;
    private final SecurityContext security;

    @Inject
    public PatientResource(PatientService service, @Context SecurityContext security) {
        this.service = service;
        this.security = security;
    }

    @Override
    public PatientDto addPatient(NewPatientDto dto) {
        return toDto(service.register(((SignedInUser) security.getUserPrincipal()).ctx(), fromDto(dto)));
    }

    private static NewPatient fromDto(NewPatientDto dto) {
        return new NewPatient(dto.getName(), dto.getBirthDate(), dto.getLocationId(), dto.getMovedInOn(),
                dto.getFirstServiceDate(), Payer.valueOf(dto.getPayer().name()), dto.getMemberId(),
                Boolean.TRUE.equals(dto.getConfirmedNew()));
    }

    private static PatientDto toDto(Patient patient) {
        return new PatientDto().id(patient.id()).name(patient.name()).birthDate(patient.birthDate())
                .locationId(patient.locationId()).movedInOn(patient.movedInOn());
    }
}
