# Attach a signed paper form

## Description

The user photographs a form that was signed on paper and records who signed it. The photo is added first with [Add a photo](upload-photo.md).

**Who:** any signed-in user  
**Permission:** FORM_EDIT  
**Ends when:** the form is listed on the patient

### Rule: Every detail is saved

- **Scenario: Signed by the patient**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "form"
  - WHEN the user attaches a form for "Ana Test" with `kind` "PROPHY_CONSENT", `formVersion` "1", `signedOn` "2026-02-01", `fileId` "form", `signer` "PATIENT Ana Test"
  - THEN the answer is 201 CREATED
  - AND the saved form has `kind` "PROPHY_CONSENT", `formVersion` "1", `signedOn` "2026-02-01", `fileId` "form", `signer` "PATIENT Ana Test"
  - AND the audit log has 1 "FORM_ATTACHED" entry
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user attaches a form for "Other Person"
  - THEN the answer is 404 NOT_FOUND
- **Scenario: Photo does not exist**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user attaches a form for "Ana Test" with an unknown `fileId`
  - THEN the answer is 422 FILE_NOT_FOUND
  - AND nothing is saved

### Rule: Consent and HIPAA forms need the patient or a representative

A representative must be on record with proof of authority. Nursing home staff may supply a medical history only. **Not confirmed:** these signer rules follow the requirements and need a healthcare attorney's confirmation.

- **Scenario: Signed by nursing home staff**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "form"
  - WHEN the user attaches a form for "Ana Test" with `kind` "PROPHY_CONSENT", `formVersion` "1", `signedOn` "2026-02-01", `fileId` "form", `signer` "FACILITY_STAFF Pat Example"
  - THEN the answer is 422 SIGNER_NOT_ALLOWED
  - AND nothing is saved
- **Scenario: Representative on record**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "form"
  - AND a representative "Lee Example" for "Ana Test"
  - WHEN the user attaches a form for "Ana Test" with `kind` "PROPHY_CONSENT", `formVersion` "1", `signedOn` "2026-02-01", `fileId` "form", `signer` "REPRESENTATIVE Lee Example"
  - THEN the answer is 201 CREATED
- **Scenario: Medical history from staff**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "form"
  - WHEN the user attaches a form for "Ana Test" with `kind` "MEDICAL_HISTORY", `formVersion` "1", `signedOn` "2026-02-01", `fileId` "form", `signer` "FACILITY_STAFF Pat Example"
  - THEN the answer is 201 CREATED

## Sequence diagram

![Attach a signed paper form](../pictures/attach-signed-form.png)

```plantuml
@startuml attach-signed-form
!include ../_style.puml
title Attach a signed paper form

actor User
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
box "files"
participant "File\nService" as FileService <<service>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : says who signed, in which role, and when
WebApp -> PatientFormResource : POST /v1/patients/{patientId}/forms/scans
PatientFormResource -> FormService : attach(ctx, patientId, formScan)
FormService -> PatientService : findDetails(ctx, patientId)
PatientService --> FormService : patient with representatives, or nothing
alt patient not found in this practice
  PatientFormResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  FormService -> FileService : exists(ctx, fileId)
  FileService --> FormService : yes or no
  FormService -> SignerRules : check(formKind, signer, representatives)
  SignerRules --> FormService : allowed or not
  alt photo not found in this practice
    PatientFormResource --> WebApp : 422 FILE_NOT_FOUND
    WebApp --> User : asks for the photo again
  else signer may not sign this form
    PatientFormResource --> WebApp : 422 SIGNER_NOT_ALLOWED
    WebApp --> User : explains who can sign
  else allowed
    group one transaction
      FormService -> FormRepository : insertScan(ctx, patientId, formScan)
      FormService -> AuditLog : record(ctx, event, subjectId)
    end
    FormService --> PatientFormResource : signed form
    PatientFormResource --> WebApp : 201 CREATED
    WebApp --> User : the form on the patient's list
  end
end
@enduml
```
