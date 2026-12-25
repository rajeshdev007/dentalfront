# Write a note

## Description

The user writes a separate note for each patient and lists the services performed. The note is sent at each pause in typing. If the connection drops, the app shows "Not saved yet", keeps the text in memory only, and sends it again.

**Who:** any signed-in user  
**Permission:** NOTE_DRAFT  
**Ends when:** "Saved" shows

### Rule: A draft is saved as it is written

- **Scenario: Draft is saved**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - WHEN the user writes a note for "Ana Test" with `text` "Cleaning done", `services` "Cleaning", and the current `baseVersion`
  - THEN the answer is 200 OK
  - AND the saved note has `text` "Cleaning done", `services` "Cleaning"
  - AND the audit log has 1 "NOTE_DRAFTED" entry

### Rule: A signed note cannot be changed

- **Scenario: Note is signed**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" is marked "SEEN" on that visit
  - AND a signed note "Cleaning done" for "Ana Test"
  - WHEN the user writes a note for "Ana Test" with `text` "Something else"
  - THEN the answer is 409 NOTE_SIGNED
  - AND the saved note has `text` "Cleaning done"

### Rule: Nobody overwrites a newer change

- **Scenario: Changed on another device**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND the note was changed on another device
  - WHEN the user writes a note for "Ana Test" with `text` "Cleaning done", and the old `baseVersion`
  - THEN the answer is 409 CHANGED_ELSEWHERE

### Rule: Practices stay separate

- **Scenario: Visit of another practice**
  - GIVEN another practice's visit
  - WHEN the user writes a note for its patient
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Write a note](../pictures/write-note.png)

```plantuml
@startuml write-note
!include ../_style.puml
title Write a note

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

User -> WebApp : writes, or picks services performed
WebApp -> NoteResource : PUT /v1/patient-visits/{patientVisitId}/note
NoteResource -> NoteService : saveDraft(ctx, patientVisitId, noteDraft)
NoteService -> VisitService : findPatientVisit(ctx, patientVisitId)
VisitService --> NoteService : patient visit or nothing
alt not found in this practice
  NoteResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  NoteService -> NoteRepository : findCurrent(ctx, patientVisitId)
  NoteRepository --> NoteService : note, empty at first
  alt already signed
    NoteResource --> WebApp : 409 NOTE_SIGNED
    WebApp --> User : offers to add a correction instead
  else changed on another device meanwhile
    NoteResource --> WebApp : 409 CHANGED_ELSEWHERE
    WebApp --> User : shows both versions
  else unchanged
    group one transaction
      NoteService -> NoteRepository : saveDraft(ctx, patientVisitId, noteDraft)
      NoteService -> AuditLog : record(ctx, event, subjectId)
    end
    NoteService --> NoteResource : note
    NoteResource --> WebApp : 200 OK
    WebApp --> User : "Saved"
  end
end
@enduml
```
