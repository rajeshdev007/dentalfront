# Sign a note

## Description

The hygienist signs a finished note. From then on it cannot be changed, only corrected.

**Who:** the hygienist  
**Permission:** NOTE_SIGN  
**Ends when:** the note shows who signed it and when

### Rule: Only a finished note can be signed

The patient is marked seen and the note is not empty.

- **Scenario: Note is signed**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" is marked "SEEN" on that visit
  - AND a draft note "Cleaning done" for "Ana Test"
  - WHEN the user signs the note for "Ana Test", with the current `baseVersion`
  - THEN the answer is 200 OK
  - AND the note shows the signer and the time
  - AND the audit log has 1 "NOTE_SIGNED" entry
- **Scenario: Patient was not seen**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND a draft note "Cleaning done" for "Ana Test"
  - WHEN the user signs the note for "Ana Test", with the current `baseVersion`
  - THEN the answer is 422 NOT_READY_TO_SIGN
- **Scenario: Note is empty**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" is marked "SEEN" on that visit
  - WHEN the user signs the note for "Ana Test", with the current `baseVersion`
  - THEN the answer is 422 NOT_READY_TO_SIGN

### Rule: The signature belongs to the text that was read

- **Scenario: Changed on another device**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" is marked "SEEN" on that visit
  - AND a draft note "Cleaning done" for "Ana Test"
  - AND the note was changed on another device
  - WHEN the user signs the note for "Ana Test", with the old `baseVersion`
  - THEN the answer is 409 CHANGED_ELSEWHERE

### Rule: Practices stay separate

- **Scenario: Visit of another practice**
  - GIVEN another practice's visit
  - WHEN the user signs the note of its patient
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Sign a note](../pictures/sign-note.png)

```plantuml
@startuml sign-note
!include ../_style.puml
title Sign a note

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

Hygienist -> WebApp : reads the note and taps "Sign"
WebApp -> NoteResource : PUT /v1/patient-visits/{patientVisitId}/note/signature
NoteResource -> NoteService : sign(ctx, patientVisitId, baseVersion)
NoteService -> VisitService : findPatientVisit(ctx, patientVisitId)
VisitService --> NoteService : patient visit or nothing
alt not found in this practice
  NoteResource --> WebApp : 404 NOT_FOUND
  WebApp --> Hygienist : "Not found"
else found
  NoteService -> NoteRepository : findCurrent(ctx, patientVisitId)
  NoteRepository --> NoteService : note, empty at first
  alt patient not marked seen, or the note is empty
    NoteResource --> WebApp : 422 NOT_READY_TO_SIGN
    WebApp --> Hygienist : says what is missing
  else already signed, or changed on another device
    NoteResource --> WebApp : 409 CHANGED_ELSEWHERE
    WebApp --> Hygienist : shows the latest version
  else ready
    group one transaction
      NoteService -> NoteRepository : markSigned(ctx, noteId, textHash)
      NoteService -> VisitService : lock(ctx, patientVisitId)
      NoteService -> AuditLog : record(ctx, event, subjectId)
    end
    NoteService --> NoteResource : signed note
    NoteResource --> WebApp : 200 OK
    WebApp --> Hygienist : the note with name and time
  end
end
@enduml
```
