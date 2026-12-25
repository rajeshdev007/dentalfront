# Add a patient

## Description

The hygienist or assistant adds a patient who lives in a nursing home, so the patient can be picked for a visit. The app keeps the nursing home, the date they moved in and who pays. It must not create duplicates or mix the records of different practices.

**Who:** any signed-in user of the practice  
**Permission:** PATIENT_EDIT  
**Starts when:** the user fills in the "New patient" screen  
**Ends when:** the patient is on the nursing home's list, or the user is told what to fix

### Rule: Every detail is saved

- **Scenario: Patient is added**
  - GIVEN a nursing home "Sunrise Care"
  - WHEN the user adds a patient at "Sunrise Care" with `name` "Ana Test", `birthDate` "1941-03-02", `movedInOn` "2026-01-05", `firstServiceDate` "2025-06-01", `payer` "MEDI_CAL", `memberId` "TEST-123"
  - THEN the answer is 201 CREATED
  - AND the saved patient at "Sunrise Care" has `name` "Ana Test", `birthDate` "1941-03-02", `movedInOn` "2026-01-05", `firstServiceDate` "2025-06-01", `payer` "MEDI_CAL", `memberId` "TEST-123"
  - AND the audit log has 1 "PATIENT_ADDED" entry
- **Scenario: A required field is missing**
  - GIVEN a nursing home "Sunrise Care"
  - WHEN the user adds a patient at "Sunrise Care" with `name` "Ana Test", `movedInOn` "2026-01-05", `payer` "SELF_PAY"
  - THEN the answer is 422 INVALID_REQUEST
  - AND the practice has 0 patients

### Rule: Practices stay separate

Another practice's location gets the same answer as one that does not exist.

- **Scenario: Location does not exist**
  - WHEN the user adds "Ana Test" born "1941-03-02" at an unknown location
  - THEN the answer is 422 INVALID_PATIENT
  - AND the practice has 0 patients
- **Scenario: Location belongs to another practice**
  - GIVEN another practice's nursing home "Other Home"
  - WHEN the user adds "Ana Test" born "1941-03-02" at "Other Home"
  - THEN the answer is 422 INVALID_PATIENT
  - AND the practice has 0 patients

### Rule: Possible duplicates are caught

The same name and birth date in the practice is a possible duplicate, whatever the capital letters. The user can confirm it is a different person.

- **Scenario: Same name and birth date**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user adds "ana test" born "1941-03-02" at "Sunrise Care"
  - THEN the answer is 409 POSSIBLE_DUPLICATE
  - AND the practice has 1 patient
- **Scenario: User confirms it is a different person**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user adds a patient at "Sunrise Care" with `name` "Ana Test", `birthDate` "1941-03-02", `movedInOn` "2026-01-05", `payer` "SELF_PAY", `confirmedNew` "true"
  - THEN the answer is 201 CREATED
  - AND the practice has 2 patients

### Rule: Nothing is saved without an audit entry

- **Scenario: Audit log cannot be written**
  - GIVEN a nursing home "Sunrise Care"
  - AND the audit log is failing
  - WHEN the user adds "Ana Test" born "1941-03-02" at "Sunrise Care"
  - THEN the answer is 500 FAILED
  - AND the practice has 0 patients

## Sequence diagram

![Add a patient](../pictures/add-patient.png)

```plantuml
@startuml add-patient
!include ../_style.puml
title Add a patient

actor User
participant "Web app" as WebApp <<web>>
box "patients"
participant "Patient\nResource" as PatientResource <<resource>>
participant "Patient\nService" as PatientService <<service>>
participant "Location\nRepository" as LocationRepository <<store>>
participant "Patient\nRepository" as PatientRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : enters the patient's details, nursing home and who pays
WebApp -> PatientResource : POST /v1/patients
alt a required field is missing
  PatientResource --> WebApp : 422 INVALID_REQUEST
  WebApp --> User : shows what to fix
else complete
  PatientResource -> PatientService : register(ctx, newPatient)
  PatientService -> LocationRepository : exists(ctx, locationId)
  LocationRepository --> PatientService : yes or no
  alt location not found in this practice
    PatientResource --> WebApp : 422 INVALID_PATIENT
    WebApp --> User : asks for a nursing home from the list
  else location found
    PatientService -> PatientRepository : hasLookalike(ctx, name, birthDate)
    PatientRepository --> PatientService : yes or no
    alt lookalike found and not confirmed as new
      PatientResource --> WebApp : 409 POSSIBLE_DUPLICATE
      WebApp --> User : "Is this the same person?"
    else new patient
      group one transaction
        PatientService -> PatientRepository : insert(ctx, patientId, newPatient)
        PatientService -> PatientRepository : insertPatientLocation(ctx, patientId, locationId, from)
        PatientService -> PatientRepository : insertCoverage(ctx, patientId, payer, memberId)
        PatientService -> AuditLog : record(ctx, event, subjectId)
      end
      PatientService --> PatientResource : patient
      PatientResource --> WebApp : 201 CREATED
      WebApp --> User : the new patient's page
    end
  end
end
@enduml
```
