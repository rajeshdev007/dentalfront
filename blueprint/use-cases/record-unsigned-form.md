# Record why a HIPAA form was not signed

## Description

When nobody can sign the HIPAA form, the user records that they tried and why it was not signed.

**Who:** any signed-in user  
**Permission:** FORM_EDIT  
**Ends when:** the HIPAA form no longer shows as missing

### Rule: Only the HIPAA form can go unsigned, and only with a reason

- **Scenario: Reason is recorded**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user records for "Ana Test" that `kind` "HIPAA" was not signed, with `reason` "No representative available"
  - THEN the answer is 201 CREATED
  - AND the form "HIPAA" of "Ana Test" is not missing
  - AND the audit log has 1 "FORM_NOT_SIGNED" entry
- **Scenario: Consent form**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user records for "Ana Test" that `kind` "PROPHY_CONSENT" was not signed, with `reason` "No representative available"
  - THEN the answer is 422 SIGNATURE_NEEDED
  - AND nothing is saved
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user records for "Other Person" that `kind` "HIPAA" was not signed, with `reason` "No representative available"
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Record why a HIPAA form was not signed](../pictures/record-unsigned-form.png)

```plantuml
@startuml record-unsigned-form
!include ../_style.puml
title Record why a HIPAA form was not signed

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

User -> WebApp : picks "Not signed" and gives the reason
WebApp -> PatientFormResource : POST /v1/patients/{patientId}/forms/attempts
PatientFormResource -> FormService : recordAttempt(ctx, patientId, formAttempt)
FormService -> PatientService : find(ctx, patientId)
PatientService --> FormService : patient or nothing
alt patient not found in this practice
  PatientFormResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else not the HIPAA form
  PatientFormResource --> WebApp : 422 SIGNATURE_NEEDED
  WebApp --> User : says this form needs a signature
else HIPAA form
  group one transaction
    FormService -> FormRepository : insertAttempt(ctx, patientId, formAttempt)
    FormService -> AuditLog : record(ctx, event, subjectId)
  end
  FormService --> PatientFormResource : recorded reason
  PatientFormResource --> WebApp : 201 CREATED
  WebApp --> User : the form is no longer missing
end
@enduml
```
