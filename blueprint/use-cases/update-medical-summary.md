# View and change the medical summary

## Description

The user sees a patient's important medications, allergies, conditions and last physician visit, and changes them during a visit. The app keeps who supplied the information.

**Who:** any signed-in user  
**Permission:** PATIENT_VIEW to see, MEDICAL_EDIT to change  
**Ends when:** the new summary shows, and the earlier version is kept

### Rule: Every detail is saved as a new version

A new patient starts with an empty summary, so the user always sees a page to fill in.

- **Scenario: Summary is changed**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user opens the medical summary of "Ana Test"
  - AND the user changes it to `medications` "Testamol 5 mg", `allergies` "Latex", `conditions` "Test condition", `lastPhysicianVisit` "2025-11-20", `physicianName` "Dr. Example", `physicianPhone` "555-0102", `suppliedBy` "Nursing home office", with the current `baseVersion`
  - THEN the answer is 200 OK
  - AND the saved summary has `medications` "Testamol 5 mg", `allergies` "Latex", `conditions` "Test condition", `lastPhysicianVisit` "2025-11-20", `physicianName` "Dr. Example", `physicianPhone` "555-0102", `suppliedBy` "Nursing home office"
  - AND the audit log has 1 "SUMMARY_CHANGED" entry
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user opens the medical summary of "Other Person"
  - THEN the answer is 404 NOT_FOUND

### Rule: Nobody overwrites a newer change

- **Scenario: Changed on another device**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user opens the medical summary of "Ana Test"
  - AND the summary is changed on another device
  - AND the user changes it to `medications` "Testamol 10 mg", with the old `baseVersion`
  - THEN the answer is 409 CHANGED_ELSEWHERE

## Sequence diagram

![View and change the medical summary](../pictures/update-medical-summary.png)

```plantuml
@startuml update-medical-summary
!include ../_style.puml
title View and change the medical summary

actor User
participant "Web app" as WebApp <<web>>
box "medical"
participant "MedicalSummary\nResource" as MedicalSummaryResource <<resource>>
participant "MedicalSummary\nService" as MedicalSummaryService <<service>>
participant "MedicalSummary\nRepository" as MedicalSummaryRepository <<store>>
end box
box "patients"
participant "Patient\nService" as PatientService <<service>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : opens the medical summary
WebApp -> MedicalSummaryResource : GET /v1/patients/{patientId}/medical-summary
MedicalSummaryResource -> MedicalSummaryService : view(ctx, patientId)
MedicalSummaryService -> PatientService : find(ctx, patientId)
PatientService --> MedicalSummaryService : patient or nothing
alt not found in this practice
  MedicalSummaryResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  MedicalSummaryService -> MedicalSummaryRepository : findCurrent(ctx, patientId)
  MedicalSummaryRepository --> MedicalSummaryService : summary, empty at first
  MedicalSummaryService -> AuditLog : record(ctx, event, subjectId)
  MedicalSummaryService --> MedicalSummaryResource : summary
  MedicalSummaryResource --> WebApp : 200 OK
  WebApp --> User : the summary and its last review date
  User -> WebApp : changes something and says who supplied it
  WebApp -> MedicalSummaryResource : PUT /v1/patients/{patientId}/medical-summary
  MedicalSummaryResource -> MedicalSummaryService : save(ctx, patientId, summaryChanges)
  MedicalSummaryService -> MedicalSummaryRepository : findCurrent(ctx, patientId)
  MedicalSummaryRepository --> MedicalSummaryService : summary
  alt changed on another device meanwhile
    MedicalSummaryResource --> WebApp : 409 CHANGED_ELSEWHERE
    WebApp --> User : shows both versions
  else unchanged
    group one transaction
      MedicalSummaryService -> MedicalSummaryRepository : insertVersion(ctx, patientId, summaryChanges)
      MedicalSummaryService -> AuditLog : record(ctx, event, subjectId)
    end
    MedicalSummaryService --> MedicalSummaryResource : summary
    MedicalSummaryResource --> WebApp : 200 OK
    WebApp --> User : the new summary
  end
end
@enduml
```
