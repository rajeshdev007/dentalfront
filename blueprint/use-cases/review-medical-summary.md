# Mark the medical summary as reviewed

## Description

Before treating a patient, the hygienist confirms that they have read the medical summary.

**Who:** the hygienist  
**Permission:** MEDICAL_REVIEW  
**Ends when:** today shows as the last review date

### Rule: A review belongs to the version that was read

- **Scenario: Reviewed**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user marks the medical summary of "Ana Test" as reviewed, with the current `baseVersion`
  - THEN the answer is 201 CREATED
  - AND the last review date is today
  - AND the audit log has 1 "SUMMARY_REVIEWED" entry
- **Scenario: Changed since it was opened**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND the summary is changed on another device
  - WHEN the user marks the medical summary of "Ana Test" as reviewed, with the old `baseVersion`
  - THEN the answer is 409 CHANGED_ELSEWHERE
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user marks the medical summary of "Other Person" as reviewed
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Mark the medical summary as reviewed](../pictures/review-medical-summary.png)

```plantuml
@startuml review-medical-summary
!include ../_style.puml
title Mark the medical summary as reviewed

actor Hygienist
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

Hygienist -> WebApp : taps "Reviewed today"
WebApp -> MedicalSummaryResource : POST /v1/patients/{patientId}/medical-summary/reviews
MedicalSummaryResource -> MedicalSummaryService : markReviewed(ctx, patientId, baseVersion)
MedicalSummaryService -> PatientService : find(ctx, patientId)
PatientService --> MedicalSummaryService : patient or nothing
alt not found in this practice
  MedicalSummaryResource --> WebApp : 404 NOT_FOUND
  WebApp --> Hygienist : "Not found"
else found
  MedicalSummaryService -> MedicalSummaryRepository : findCurrent(ctx, patientId)
  MedicalSummaryRepository --> MedicalSummaryService : summary
  alt changed since it was opened
    MedicalSummaryResource --> WebApp : 409 CHANGED_ELSEWHERE
    WebApp --> Hygienist : shows the new version to read
  else unchanged
    group one transaction
      MedicalSummaryService -> MedicalSummaryRepository : insertReview(ctx, patientId, baseVersion)
      MedicalSummaryService -> AuditLog : record(ctx, event, subjectId)
    end
    MedicalSummaryService --> MedicalSummaryResource : summary
    MedicalSummaryResource --> WebApp : 201 CREATED
    WebApp --> Hygienist : today as the last review date
  end
end
@enduml
```
