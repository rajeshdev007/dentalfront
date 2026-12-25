# Sign a form on the screen

## Description

The patient or their representative reads a form on the user's phone or iPad, answers it, and signs with a finger. The picture of the signature is added with [Add a photo](upload-photo.md).

**Who:** any signed-in user  
**Permission:** FORM_EDIT  
**Ends when:** the form shows the signer, their role and authority, the date and the form version

### Rule: Every detail is saved

- **Scenario: Patient signs**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "signature"
  - WHEN the user opens the blank form "PROPHY_CONSENT" for "Ana Test"
  - AND the signer signs it with `kind` "PROPHY_CONSENT", `formVersion` "1", `answers` "Agrees: yes", `signatureFileId` "signature", `signer` "PATIENT Ana Test"
  - THEN the answer is 201 CREATED
  - AND the saved form has `kind` "PROPHY_CONSENT", `formVersion` "1", `answers` "Agrees: yes", `signatureFileId` "signature", `signer` "PATIENT Ana Test"
  - AND the audit log has 1 "FORM_SIGNED" entry
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user opens the blank form "PROPHY_CONSENT" for "Other Person"
  - THEN the answer is 404 NOT_FOUND

### Rule: The same signer rules apply as on paper

See [Attach a signed paper form](attach-signed-form.md). **Not confirmed:** these signer rules follow the requirements and need a healthcare attorney's confirmation.

- **Scenario: Nursing home staff**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "signature"
  - WHEN the user opens the blank form "PROPHY_CONSENT" for "Ana Test"
  - AND the signer signs it with `kind` "PROPHY_CONSENT", `formVersion` "1", `answers` "Agrees: yes", `signatureFileId` "signature", `signer` "FACILITY_STAFF Pat Example"
  - THEN the answer is 422 SIGNER_NOT_ALLOWED
  - AND nothing is saved

### Rule: The signature belongs to the form version that was read

- **Scenario: Form was replaced meanwhile**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "signature"
  - WHEN the user opens the blank form "PROPHY_CONSENT" for "Ana Test"
  - AND a new version of the form is published
  - AND the signer signs it with `kind` "PROPHY_CONSENT", `formVersion` "1", `answers` "Agrees: yes", `signatureFileId` "signature", `signer` "PATIENT Ana Test"
  - THEN the answer is 409 FORM_CHANGED
  - AND nothing is saved

## Sequence diagram

![Sign a form on the screen](../pictures/sign-form-on-screen.png)

```plantuml
@startuml sign-form-on-screen
!include ../_style.puml
title Sign a form on the screen

actor User
actor Signer
participant "Web app" as WebApp <<web>>
box "forms"
participant "PatientForm\nResource" as PatientFormResource <<resource>>
participant "Form\nService" as FormService <<service>>
participant "Signer\nRules" as SignerRules <<service>>
participant "Form\nRepository" as FormRepository <<store>>
end box
box "patients"
participant "Patient\nService" as PatientService <<service>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : picks the patient and the form
WebApp -> PatientFormResource : GET /v1/patients/{patientId}/forms/blank/{formKind}
PatientFormResource -> FormService : openBlank(ctx, patientId, formKind)
FormService -> PatientService : findDetails(ctx, patientId)
PatientService --> FormService : patient with representatives, or nothing
alt patient not found in this practice
  PatientFormResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  FormService -> FormRepository : findCurrentVersion(ctx, formKind)
  FormRepository --> FormService : form version
  FormService -> AuditLog : record(ctx, event, subjectId)
  FormService --> PatientFormResource : blank form
  PatientFormResource --> WebApp : 200 OK
  WebApp --> Signer : the form to read
  Signer -> WebApp : answers, says who they are and signs
  WebApp -> PatientFormResource : POST /v1/patients/{patientId}/forms
  PatientFormResource -> FormService : sign(ctx, patientId, filledForm)
  FormService -> PatientService : findDetails(ctx, patientId)
  PatientService --> FormService : patient with representatives
  FormService -> FormRepository : findCurrentVersion(ctx, formKind)
  FormRepository --> FormService : form version
  FormService -> SignerRules : check(formKind, signer, representatives)
  SignerRules --> FormService : allowed or not
  alt form version is no longer current
    PatientFormResource --> WebApp : 409 FORM_CHANGED
    WebApp --> User : shows the new version to read
  else signer may not sign this form
    PatientFormResource --> WebApp : 422 SIGNER_NOT_ALLOWED
    WebApp --> User : explains who can sign
  else allowed
    group one transaction
      FormService -> FormRepository : insertSigned(ctx, patientId, filledForm)
      FormService -> AuditLog : record(ctx, event, subjectId)
    end
    FormService --> PatientFormResource : signed form
    PatientFormResource --> WebApp : 201 CREATED
    WebApp --> User : the signed form
  end
end
@enduml
```
