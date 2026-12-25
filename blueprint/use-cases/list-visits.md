# List visits

## Description

The home screen lists today's visits and the ones coming up.

**Who:** any signed-in user  
**Permission:** PATIENT_VIEW  
**Ends when:** the list of visits shows

### Rule: The list starts today

- **Scenario: Past and coming visits**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" yesterday with "Ana Test"
  - AND a visit to "Sunrise Care" tomorrow with "Ana Test"
  - WHEN the user opens the visits list
  - THEN the answer is 200 OK
  - AND the list has 1 visit
  - AND the audit log has 1 "VISITS_LISTED" entry

## Sequence diagram

![List visits](../pictures/list-visits.png)

```plantuml
@startuml list-visits
!include ../_style.puml
title List visits

actor User
participant "Web app" as WebApp <<web>>
box "visits"
participant "Visit\nResource" as VisitResource <<resource>>
participant "Visit\nService" as VisitService <<service>>
participant "Visit\nRepository" as VisitRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : opens the app
WebApp -> VisitResource : GET /v1/visits
VisitResource -> VisitService : list(ctx)
VisitService -> VisitRepository : findFrom(ctx, date)
VisitRepository --> VisitService : visits
VisitService -> AuditLog : record(ctx, event, subjectId)
VisitService --> VisitResource : visits
VisitResource --> WebApp : 200 OK
WebApp --> User : today's visits and the ones coming up
@enduml
```
