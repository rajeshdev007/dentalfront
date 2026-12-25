# Correct a signed note

## Description

The hygienist adds a correction to a signed note. The original text stays.

**Who:** the hygienist  
**Permission:** NOTE_SIGN  
**Ends when:** the correction shows below the original text

### Rule: The original text never changes

- **Scenario: Correction is added**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" is marked "SEEN" on that visit
  - AND a signed note "Cleaning done" for "Ana Test"
  - WHEN the user corrects the note for "Ana Test" with `text` "Upper teeth only"
  - THEN the answer is 201 CREATED
  - AND the note shows "Cleaning done" with the correction "Upper teeth only"
  - AND the audit log has 1 "NOTE_CORRECTED" entry
- **Scenario: Note is still a draft**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND a draft note "Cleaning done" for "Ana Test"
  - WHEN the user corrects the note for "Ana Test" with `text` "Upper teeth only"
  - THEN the answer is 409 NOTE_NOT_SIGNED

### Rule: Practices stay separate

- **Scenario: Visit of another practice**
  - GIVEN another practice's visit
  - WHEN the user corrects the note of its patient
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Correct a signed note](../pictures/correct-note.png)

```plantuml
@startuml correct-note
!include ../_style.puml
title Correct a signed note

actor Hygienist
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

Hygienist -> WebApp : writes a correction
WebApp -> NoteResource : POST /v1/patient-visits/{patientVisitId}/note/corrections
NoteResource -> NoteService : correct(ctx, patientVisitId, text)
NoteService -> VisitService : findPatientVisit(ctx, patientVisitId)
VisitService --> NoteService : patient visit or nothing
alt not found in this practice
  NoteResource --> WebApp : 404 NOT_FOUND
  WebApp --> Hygienist : "Not found"
else found
  NoteService -> NoteRepository : findCurrent(ctx, patientVisitId)
  NoteRepository --> NoteService : note, empty at first
  alt not signed yet
    NoteResource --> WebApp : 409 NOTE_NOT_SIGNED
    WebApp --> Hygienist : opens the draft to edit
  else signed
    group one transaction
      NoteService -> NoteRepository : insertCorrection(ctx, noteId, text)
      NoteService -> AuditLog : record(ctx, event, subjectId)
    end
    NoteService --> NoteResource : note with corrections
    NoteResource --> WebApp : 201 CREATED
    WebApp --> Hygienist : the original text with the correction below it
  end
end
@enduml
```
