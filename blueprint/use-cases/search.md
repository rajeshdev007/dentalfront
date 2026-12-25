# Search

## Description

The user types part of a name and sees matching patients and locations. The text is sent in the request body, so a patient's name never ends up in a web address or a log.

**Who:** any signed-in user  
**Permission:** PATIENT_VIEW  
**Ends when:** matching patients and locations show

### Rule: Search covers patients and locations of this practice

- **Scenario: Matches both**
  - GIVEN a nursing home "Ana House"
  - AND a patient "Ana Test" born "1941-03-02" at "Ana House"
  - WHEN the user searches for `text` "ana"
  - THEN the answer is 200 OK
  - AND the results show the patient "Ana Test" and the location "Ana House"
  - AND the audit log has 1 "SEARCHED" entry
- **Scenario: No match**
  - WHEN the user searches for `text` "zzz"
  - THEN the answer is 200 OK
  - AND the results are empty
- **Scenario: Another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user searches for `text` "Other"
  - THEN the answer is 200 OK
  - AND the results are empty

## Sequence diagram

![Search](../pictures/search.png)

```plantuml
@startuml search
!include ../_style.puml
title Search

actor User
participant "Web app" as WebApp <<web>>
box "patients"
participant "Search\nResource" as SearchResource <<resource>>
participant "Search\nService" as SearchService <<service>>
participant "Patient\nRepository" as PatientRepository <<store>>
participant "Location\nRepository" as LocationRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : types part of a name
WebApp -> SearchResource : POST /v1/searches
SearchResource -> SearchService : search(ctx, text)
SearchService -> PatientRepository : searchByName(ctx, text)
PatientRepository --> SearchService : patients
SearchService -> LocationRepository : searchByName(ctx, text)
LocationRepository --> SearchService : locations
SearchService -> AuditLog : record(ctx, event, subjectId)
SearchService --> SearchResource : patients and locations
SearchResource --> WebApp : 200 OK
WebApp --> User : two short lists, or "No matches"
@enduml
```
