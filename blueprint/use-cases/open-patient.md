# Open a patient

## Description

The user opens a patient's page: personal details, who pays, where they live now and before, and who may sign for them.

**Who:** any signed-in user  
**Permission:** PATIENT_VIEW  
**Ends when:** the patient's page shows

### Rule: Every view is recorded

- **Scenario: Patient is opened**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user opens "Ana Test"
  - THEN the answer is 200 OK
  - AND the audit log has 1 "PATIENT_VIEWED" entry
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user opens "Other Person"
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Open a patient](../pictures/open-patient.png)

```plantuml
@startuml open-patient
!include ../_style.puml
title Open a patient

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

User -> WebApp : opens a patient
WebApp -> PatientResource : GET /v1/patients/{patientId}
PatientResource -> PatientService : open(ctx, patientId)
PatientService -> PatientRepository : findDetails(ctx, patientId)
PatientRepository --> PatientService : patient details or nothing
alt not found in this practice
  PatientResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  PatientService -> AuditLog : record(ctx, event, subjectId)
  PatientService --> PatientResource : patient details
  PatientResource --> WebApp : 200 OK
  WebApp --> User : the patient's page
end
@enduml
```
