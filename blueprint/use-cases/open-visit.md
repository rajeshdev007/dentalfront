# Open a visit and see who is ready

## Description

The user opens a visit on their phone. Each patient shows as ready or not ready, with the reason. The app warns but does not stop the hygienist.

**Who:** any signed-in user  
**Permission:** PATIENT_VIEW  
**Ends when:** the visit shows, with a flag beside each patient who is not ready

### Rule: A patient without signed forms is not ready

The three forms are prophy consent, medical history and HIPAA. A recorded reason counts for the HIPAA form.

- **Scenario: Consent is missing**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - WHEN the user opens that visit
  - THEN the answer is 200 OK
  - AND "Ana Test" is not ready because of "PROPHY_CONSENT"
  - AND the audit log has 1 "VISIT_VIEWED" entry
- **Scenario: All forms are in place**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" has all three forms
  - WHEN the user opens that visit
  - THEN the answer is 200 OK
  - AND "Ana Test" is ready

### Rule: A prescription is needed from 18 months after the first service

Without a first service date, the first visit where the patient was marked seen counts.

- **Scenario: Prescription is missing**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" has all three forms
  - AND the first service of "Ana Test" was on "2024-08-03"
  - WHEN the user opens that visit
  - THEN the answer is 200 OK
  - AND "Ana Test" is not ready because of "PRESCRIPTION"
- **Scenario: Not needed yet**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" has all three forms
  - AND the first service of "Ana Test" was on "2024-08-04"
  - WHEN the user opens that visit
  - THEN the answer is 200 OK
  - AND "Ana Test" is ready

### Rule: Practices stay separate

- **Scenario: Visit of another practice**
  - GIVEN another practice's visit
  - WHEN the user opens that visit
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Open a visit and see who is ready](../pictures/open-visit.png)

```plantuml
@startuml open-visit
!include ../_style.puml
title Open a visit and see who is ready

actor User
participant "Web app" as WebApp <<web>>
box "visits"
participant "Visit\nResource" as VisitResource <<resource>>
participant "Visit\nService" as VisitService <<service>>
participant "Visit\nRepository" as VisitRepository <<store>>
end box
box "patients"
participant "Patient\nService" as PatientService <<service>>
end box
box "forms"
participant "Form\nService" as FormService <<service>>
end box
box "medical"
participant "Prescription\nService" as PrescriptionService <<service>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : opens a visit
WebApp -> VisitResource : GET /v1/visits/{visitId}
VisitResource -> VisitService : open(ctx, visitId)
VisitService -> VisitRepository : find(ctx, visitId)
VisitRepository --> VisitService : visit or nothing
alt not found in this practice
  VisitResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  VisitService -> PatientService : summaries(ctx, patientIds)
  PatientService --> VisitService : names and first service dates
  VisitService -> VisitRepository : findFirstSeen(ctx, patientIds)
  VisitRepository --> VisitService : first seen dates
  VisitService -> FormService : missingForms(ctx, patientIds)
  FormService --> VisitService : missing forms of each patient
  VisitService -> PrescriptionService : statusFor(ctx, firstServiceDates, date)
  PrescriptionService --> VisitService : not needed, valid or missing
  VisitService -> AuditLog : record(ctx, event, subjectId)
  VisitService --> VisitResource : visit with flags
  VisitResource --> WebApp : 200 OK
  WebApp --> User : the patients, with a reason beside each one not ready
end
@enduml
```
