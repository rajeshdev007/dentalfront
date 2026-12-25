# Open a nursing home

## Description

The user opens a nursing home and sees the patients who live there now, and when each was last seen.

**Who:** any signed-in user  
**Permission:** PATIENT_VIEW  
**Ends when:** the list of patients shows

### Rule: The list shows who lives there today

- **Scenario: One patient, seen once**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" is marked "SEEN" on that visit
  - WHEN the user opens the nursing home "Sunrise Care"
  - THEN the answer is 200 OK
  - AND the list shows "Ana Test" last seen on "2026-02-03"
  - AND the audit log has 1 "NURSING_HOME_VIEWED" entry
- **Scenario: Patient moved away**
  - GIVEN a nursing home "Sunrise Care"
  - AND a nursing home "Hill House"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND "Ana Test" moved to "Hill House"
  - WHEN the user opens the nursing home "Sunrise Care"
  - THEN the answer is 200 OK
  - AND the list is empty
- **Scenario: Nursing home of another practice**
  - GIVEN another practice's nursing home "Other Home"
  - WHEN the user opens the nursing home "Other Home"
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Open a nursing home](../pictures/open-nursing-home.png)

```plantuml
@startuml open-nursing-home
!include ../_style.puml
title Open a nursing home

actor User
participant "Web app" as WebApp <<web>>
box "visits"
participant "NursingHome\nResource" as NursingHomeResource <<resource>>
participant "Visit\nService" as VisitService <<service>>
participant "Visit\nRepository" as VisitRepository <<store>>
end box
box "patients"
participant "Location\nService" as LocationService <<service>>
participant "Patient\nService" as PatientService <<service>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : opens a nursing home
WebApp -> NursingHomeResource : GET /v1/nursing-homes/{locationId}
NursingHomeResource -> VisitService : openNursingHome(ctx, locationId)
VisitService -> LocationService : find(ctx, locationId)
LocationService --> VisitService : location or nothing
alt not found in this practice
  NursingHomeResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  VisitService -> PatientService : patientsAt(ctx, locationId, date)
  PatientService --> VisitService : patients
  VisitService -> VisitRepository : findLastSeen(ctx, patientIds)
  VisitRepository --> VisitService : last seen dates
  VisitService -> AuditLog : record(ctx, event, subjectId)
  VisitService --> NursingHomeResource : patients with last seen dates
  NursingHomeResource --> WebApp : 200 OK
  WebApp --> User : the list of patients
end
@enduml
```
