# Change a patient's details

## Description

The user corrects a patient's name, birth date, first service date or who pays. Earlier versions are kept.

**Who:** any signed-in user  
**Permission:** PATIENT_EDIT  
**Ends when:** the new details show, and the earlier version is kept

### Rule: Changes keep the earlier version

- **Scenario: Payer changes**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user changes "Ana Test" to `name` "Ana Test", `birthDate` "1941-03-02", `firstServiceDate` "2025-06-01", `payer` "MEDI_CAL", `memberId` "TEST-123", with the current `baseVersion`
  - THEN the answer is 200 OK
  - AND the saved patient has `payer` "MEDI_CAL", `memberId` "TEST-123"
  - AND "Ana Test" has 2 versions
  - AND the audit log has 1 "PATIENT_CHANGED" entry
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user changes "Other Person" to `name` "New Name"
  - THEN the answer is 404 NOT_FOUND

### Rule: Nobody overwrites a newer change

- **Scenario: Changed on another device**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND "Ana Test" was changed on another device
  - WHEN the user changes "Ana Test" to `name` "New Name", with the old `baseVersion`
  - THEN the answer is 409 CHANGED_ELSEWHERE

## Sequence diagram

![Change a patient's details](../pictures/update-patient.png)

```plantuml
@startuml update-patient
!include ../_style.puml
title Change a patient's details

actor User
participant "Web app" as WebApp <<web>>
box "patients"
participant "Patient\nResource" as PatientResource <<resource>>
participant "Patient\nService" as PatientService <<service>>
participant "Patient\nRepository" as PatientRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : changes the details
WebApp -> PatientResource : PUT /v1/patients/{patientId}
PatientResource -> PatientService : change(ctx, patientId, changes)
PatientService -> PatientRepository : findDetails(ctx, patientId)
PatientRepository --> PatientService : patient details or nothing
alt not found in this practice
  PatientResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else changed on another device meanwhile
  PatientResource --> WebApp : 409 CHANGED_ELSEWHERE
  WebApp --> User : shows both versions
else unchanged
  group one transaction
    PatientService -> PatientRepository : insertVersion(ctx, patientId, changes)
    PatientService -> AuditLog : record(ctx, event, subjectId)
  end
  PatientService --> PatientResource : patient details
  PatientResource --> WebApp : 200 OK
  WebApp --> User : the new details
end
@enduml
```
