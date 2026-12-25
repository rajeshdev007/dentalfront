# Plan a visit

## Description

The user chooses a place and a date, then picks the patients to see and who is going. The list to pick from comes from [Open a nursing home](open-nursing-home.md).

**Who:** any signed-in user  
**Permission:** VISIT_EDIT  
**Ends when:** the visit is on the list of visits

### Rule: Every detail is saved

- **Scenario: Visit is planned**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user plans a visit with `locationId` "Sunrise Care", `visitDate` "2026-02-03", `patientIds` "Ana Test", `attendingUserIds` "the hygienist"
  - THEN the answer is 201 CREATED
  - AND the saved visit has `locationId` "Sunrise Care", `visitDate` "2026-02-03", `patientIds` "Ana Test", `attendingUserIds` "the hygienist"
  - AND the audit log has 1 "VISIT_PLANNED" entry

### Rule: Only patients who live there on that date

- **Scenario: Patient lives elsewhere**
  - GIVEN a nursing home "Sunrise Care"
  - AND a nursing home "Hill House"
  - AND a patient "Ana Test" born "1941-03-02" at "Hill House"
  - WHEN the user plans a visit with `locationId` "Sunrise Care", `visitDate` "2026-02-03", `patientIds` "Ana Test", `attendingUserIds` "the hygienist"
  - THEN the answer is 422 INVALID_VISIT
  - AND nothing is saved

## Sequence diagram

![Plan a visit](../pictures/plan-visit.png)

```plantuml
@startuml plan-visit
!include ../_style.puml
title Plan a visit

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
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : picks the place, date, patients and who is going
WebApp -> VisitResource : POST /v1/visits
VisitResource -> VisitService : plan(ctx, newVisit)
VisitService -> PatientService : patientsAt(ctx, locationId, date)
PatientService --> VisitService : patients
alt no patient picked, or one does not live there on that date
  VisitResource --> WebApp : 422 INVALID_VISIT
  WebApp --> User : shows which patients to fix
else valid
  group one transaction
    VisitService -> VisitRepository : insert(ctx, visitId, newVisit)
    VisitService -> AuditLog : record(ctx, event, subjectId)
  end
  VisitService --> VisitResource : visit
  VisitResource --> WebApp : 201 CREATED
  WebApp --> User : the planned visit
end
@enduml
```
