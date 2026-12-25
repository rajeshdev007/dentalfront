# Move a patient

## Description

A patient moves to another nursing home or to a private home. Their history stays with them.

**Who:** any signed-in user  
**Permission:** PATIENT_EDIT  
**Ends when:** the patient is listed at the new place

### Rule: Earlier places are kept

- **Scenario: Patient moves**
  - GIVEN a nursing home "Sunrise Care"
  - AND a nursing home "Hill House"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user moves "Ana Test" to "Hill House" with `movedInOn` "2026-03-01"
  - THEN the answer is 201 CREATED
  - AND "Ana Test" lives at "Hill House" from "2026-03-01"
  - AND "Ana Test" lived at "Sunrise Care" until "2026-03-01"
  - AND the audit log has 1 "PATIENT_MOVED" entry

### Rule: A home patient needs a reason for home care

The license allows care at home for homebound patients, so the app records why.

- **Scenario: Reason is missing**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a private home "Test Home"
  - WHEN the user moves "Ana Test" to "Test Home" with `movedInOn` "2026-03-01"
  - THEN the answer is 422 HOMEBOUND_REASON_MISSING
  - AND nothing is saved
- **Scenario: Reason is given**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a private home "Test Home"
  - WHEN the user moves "Ana Test" to "Test Home" with `movedInOn` "2026-03-01", `homeboundReason` "Cannot travel"
  - THEN the answer is 201 CREATED

### Rule: Practices stay separate

- **Scenario: Place does not exist**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user moves "Ana Test" to an unknown location
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Move a patient](../pictures/move-patient.png)

```plantuml
@startuml move-patient
!include ../_style.puml
title Move a patient

actor User
participant "Web app" as WebApp <<web>>
box "patients"
participant "Patient\nResource" as PatientResource <<resource>>
participant "Patient\nService" as PatientService <<service>>
participant "Patient\nRepository" as PatientRepository <<store>>
participant "Location\nRepository" as LocationRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : picks the new place and the date
WebApp -> PatientResource : POST /v1/patients/{patientId}/locations
PatientResource -> PatientService : move(ctx, patientId, patientMove)
PatientService -> PatientRepository : find(ctx, patientId)
PatientRepository --> PatientService : patient or nothing
PatientService -> LocationRepository : find(ctx, locationId)
LocationRepository --> PatientService : location or nothing
alt patient or place not found in this practice
  PatientResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else private home without a homebound reason
  PatientResource --> WebApp : 422 HOMEBOUND_REASON_MISSING
  WebApp --> User : asks why the patient is homebound
else complete
  group one transaction
    PatientService -> PatientRepository : endPatientLocation(ctx, patientId, until)
    PatientService -> PatientRepository : insertPatientLocation(ctx, patientId, locationId, from)
    PatientService -> PatientRepository : saveHomeboundReason(ctx, patientId, homeboundReason)
    PatientService -> AuditLog : record(ctx, event, subjectId)
  end
  PatientService --> PatientResource : patient details
  PatientResource --> WebApp : 201 CREATED
  WebApp --> User : the new place, with earlier places listed
end
@enduml
```
