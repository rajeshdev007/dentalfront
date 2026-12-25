# Mark a patient seen, not seen or refused

## Description

During the visit, the user marks what happened with each patient.

**Who:** any signed-in user  
**Permission:** VISIT_EDIT  
**Ends when:** the new status shows

### Rule: The status can change until the note is signed

- **Scenario: Marked seen**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - WHEN the user marks "Ana Test" with `status` "SEEN", with the current `baseVersion`
  - THEN the answer is 200 OK
  - AND "Ana Test" shows as "SEEN" on that visit
  - AND the audit log has 1 "PATIENT_MARKED" entry
- **Scenario: Note already signed**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" is marked "SEEN" on that visit
  - AND a signed note "Cleaning done" for "Ana Test"
  - WHEN the user marks "Ana Test" with `status` "REFUSED", with the current `baseVersion`
  - THEN the answer is 409 VISIT_LOCKED

### Rule: Nobody overwrites a newer change

- **Scenario: Changed on another device**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND the status was changed on another device
  - WHEN the user marks "Ana Test" with `status` "SEEN", with the old `baseVersion`
  - THEN the answer is 409 CHANGED_ELSEWHERE

### Rule: Practices stay separate

- **Scenario: Visit of another practice**
  - GIVEN another practice's visit
  - WHEN the user marks its patient with `status` "SEEN"
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Mark a patient seen, not seen or refused](../pictures/mark-patient.png)

```plantuml
@startuml mark-patient
!include ../_style.puml
title Mark a patient seen, not seen or refused

actor User
participant "Web app" as WebApp <<web>>
box "visits"
participant "PatientVisit\nResource" as PatientVisitResource <<resource>>
participant "Visit\nService" as VisitService <<service>>
participant "Visit\nRepository" as VisitRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : taps seen, not seen or refused
WebApp -> PatientVisitResource : PUT /v1/patient-visits/{patientVisitId}/status
PatientVisitResource -> VisitService : mark(ctx, patientVisitId, statusChange)
VisitService -> VisitRepository : findPatientVisit(ctx, patientVisitId)
VisitRepository --> VisitService : patient visit or nothing
alt not found in this practice
  PatientVisitResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else the note is already signed
  PatientVisitResource --> WebApp : 409 VISIT_LOCKED
  WebApp --> User : says the status can no longer change
else changed on another device meanwhile
  PatientVisitResource --> WebApp : 409 CHANGED_ELSEWHERE
  WebApp --> User : shows the newer status
else unchanged
  group one transaction
    VisitService -> VisitRepository : updateStatus(ctx, patientVisitId, statusChange)
    VisitService -> AuditLog : record(ctx, event, subjectId)
  end
  VisitService --> PatientVisitResource : patient visit
  PatientVisitResource --> WebApp : 200 OK
  WebApp --> User : the new status
end
@enduml
```
