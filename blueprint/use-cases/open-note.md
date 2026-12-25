# Open a note

## Description

The user opens a patient's note for a visit, with its corrections. Before anything is written, the note is empty.

**Who:** any signed-in user  
**Permission:** PATIENT_VIEW  
**Ends when:** the note shows

### Rule: Every view is recorded

- **Scenario: Note is opened**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND a draft note "Cleaning done" for "Ana Test"
  - WHEN the user opens the note for "Ana Test"
  - THEN the answer is 200 OK
  - AND the audit log has 1 "NOTE_VIEWED" entry
- **Scenario: Visit of another practice**
  - GIVEN another practice's visit
  - WHEN the user opens the note of its patient
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Open a note](../pictures/open-note.png)

```plantuml
@startuml open-note
!include ../_style.puml
title Open a note

actor User
participant "Web app" as WebApp <<web>>
box "notes"
participant "Note\nResource" as NoteResource <<resource>>
participant "Note\nService" as NoteService <<service>>
participant "Note\nRepository" as NoteRepository <<store>>
end box
box "visits"
participant "Visit\nService" as VisitService <<service>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : opens a note
WebApp -> NoteResource : GET /v1/patient-visits/{patientVisitId}/note
NoteResource -> NoteService : open(ctx, patientVisitId)
NoteService -> VisitService : findPatientVisit(ctx, patientVisitId)
VisitService --> NoteService : patient visit or nothing
alt not found in this practice
  NoteResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  NoteService -> NoteRepository : findCurrent(ctx, patientVisitId)
  NoteRepository --> NoteService : note, empty at first
  NoteService -> AuditLog : record(ctx, event, subjectId)
  NoteService --> NoteResource : note
  NoteResource --> WebApp : 200 OK
  WebApp --> User : the note
end
@enduml
```
