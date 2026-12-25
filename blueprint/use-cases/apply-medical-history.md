# Fill the medical summary from a form

## Description

The hygienist compares the answers of a signed medical history form with the current medical summary and accepts the changes, so nothing is typed twice.

**Who:** the hygienist  
**Permission:** MEDICAL_REVIEW  
**Ends when:** the summary has the accepted answers and shows as reviewed today

### Rule: Nothing changes until the hygienist accepts it

- **Scenario: Changes are accepted**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND "Ana Test" signed the form "MEDICAL_HISTORY" with the medication "Testamol 5 mg"
  - WHEN the user compares that form with the summary
  - AND the user accepts `medications` "Testamol 5 mg", with the current `baseVersion`
  - THEN the answer is 200 OK
  - AND the saved summary has `medications` "Testamol 5 mg"
  - AND the last review date is today
  - AND the audit log has 1 "FORM_APPLIED" entry
- **Scenario: Not a medical history form**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND "Ana Test" signed the form "PROPHY_CONSENT"
  - WHEN the user compares that form with the summary
  - THEN the answer is 404 NOT_FOUND

### Rule: Nobody overwrites a newer change

- **Scenario: Summary changed meanwhile**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND "Ana Test" signed the form "MEDICAL_HISTORY" with the medication "Testamol 5 mg"
  - WHEN the user compares that form with the summary
  - AND the summary is changed on another device
  - AND the user accepts `medications` "Testamol 5 mg", with the old `baseVersion`
  - THEN the answer is 409 CHANGED_ELSEWHERE

## Sequence diagram

![Fill the medical summary from a form](../pictures/apply-medical-history.png)

```plantuml
@startuml apply-medical-history
!include ../_style.puml
title Fill the medical summary from a form

actor Hygienist
participant "Web app" as WebApp <<web>>
box "forms"
participant "FormSummary\nResource" as FormSummaryResource <<resource>>
participant "Form\nService" as FormService <<service>>
participant "Form\nRepository" as FormRepository <<store>>
end box
box "medical"
participant "MedicalSummary\nService" as MedicalSummaryService <<service>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

Hygienist -> WebApp : opens a signed medical history form
WebApp -> FormSummaryResource : GET /v1/forms/{formId}/summary-proposal
FormSummaryResource -> FormService : propose(ctx, formId)
FormService -> FormRepository : findSigned(ctx, formId)
FormRepository --> FormService : signed form or nothing
alt not found in this practice, or not a medical history form
  FormSummaryResource --> WebApp : 404 NOT_FOUND
  WebApp --> Hygienist : "Not found"
else found
  FormService -> MedicalSummaryService : view(ctx, patientId)
  MedicalSummaryService --> FormService : current summary
  FormService -> AuditLog : record(ctx, event, subjectId)
  FormService --> FormSummaryResource : answers beside the summary
  FormSummaryResource --> WebApp : 200 OK
  WebApp --> Hygienist : what would change
  Hygienist -> WebApp : accepts or edits each change
  WebApp -> FormSummaryResource : PUT /v1/forms/{formId}/summary-proposal
  FormSummaryResource -> FormService : accept(ctx, formId, summaryChanges)
  FormService -> FormRepository : findSigned(ctx, formId)
  FormRepository --> FormService : signed form
  FormService -> MedicalSummaryService : view(ctx, patientId)
  MedicalSummaryService --> FormService : current summary
  alt summary changed meanwhile
    FormSummaryResource --> WebApp : 409 CHANGED_ELSEWHERE
    WebApp --> Hygienist : shows the new comparison
  else unchanged
    group one transaction
      FormService -> MedicalSummaryService : save(ctx, patientId, summaryChanges)
      MedicalSummaryService --> FormService : new version
      FormService -> MedicalSummaryService : markReviewed(ctx, patientId, baseVersion)
      FormService -> FormRepository : markApplied(ctx, formId)
      FormService -> AuditLog : record(ctx, event, subjectId)
    end
    FormService --> FormSummaryResource : summary
    FormSummaryResource --> WebApp : 200 OK
    WebApp --> Hygienist : the summary, reviewed today
  end
end
@enduml
```
