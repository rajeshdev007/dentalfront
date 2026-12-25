# See a patient's forms

## Description

The user sees which forms a patient has signed, who signed each one and in which role, and which are still missing.

**Who:** any signed-in user  
**Permission:** PATIENT_VIEW  
**Ends when:** the list of forms shows

### Rule: Every signed form shows its signer

- **Scenario: One signed form**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND "Ana Test" signed the form "PROPHY_CONSENT"
  - WHEN the user opens the forms of "Ana Test"
  - THEN the answer is 200 OK
  - AND the list shows "PROPHY_CONSENT" with the signer, role, date and form version
  - AND the audit log has 1 "FORMS_VIEWED" entry
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user opens the forms of "Other Person"
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![See a patient's forms](../pictures/list-patient-forms.png)

```plantuml
@startuml list-patient-forms
!include ../_style.puml
title See a patient's forms

actor User
participant "Web app" as WebApp <<web>>
box "forms"
participant "PatientForm\nResource" as PatientFormResource <<resource>>
participant "Form\nService" as FormService <<service>>
participant "Form\nRepository" as FormRepository <<store>>
end box
box "patients"
participant "Patient\nService" as PatientService <<service>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : opens the patient's forms
WebApp -> PatientFormResource : GET /v1/patients/{patientId}/forms
PatientFormResource -> FormService : list(ctx, patientId)
FormService -> PatientService : find(ctx, patientId)
PatientService --> FormService : patient or nothing
alt not found in this practice
  PatientFormResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  FormService -> FormRepository : findByPatient(ctx, patientId)
  FormRepository --> FormService : signed forms and recorded reasons
  FormService -> AuditLog : record(ctx, event, subjectId)
  FormService --> PatientFormResource : forms
  PatientFormResource --> WebApp : 200 OK
  WebApp --> User : signed and missing forms
end
@enduml
```
