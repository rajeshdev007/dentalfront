# Record who may sign for a patient

## Description

The user records a person with authority to make health care decisions for a patient, and who supplied that information. A photo of the proof is added first with [Add a photo](upload-photo.md).

**Who:** any signed-in user  
**Permission:** PATIENT_EDIT  
**Ends when:** the representative can be chosen as a signer

### Rule: Every detail is saved

- **Scenario: Representative with proof**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "proof"
  - WHEN the user adds a representative for "Ana Test" with `name` "Lee Example", `relationship` "Daughter", `authority` "HEALTH_CARE_AGENT", `phone` "555-0101", `suppliedBy` "Nursing home office", `proofFileId` "proof"
  - THEN the answer is 201 CREATED
  - AND the saved representative has `name` "Lee Example", `relationship` "Daughter", `authority` "HEALTH_CARE_AGENT", `phone` "555-0101", `suppliedBy` "Nursing home office", `proofFileId` "proof"
  - AND the audit log has 1 "REPRESENTATIVE_ADDED" entry
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user adds a representative for "Other Person" with `name` "Lee Example"
  - THEN the answer is 404 NOT_FOUND

### Rule: The proof must be in this practice

- **Scenario: Photo does not exist**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - WHEN the user adds a representative for "Ana Test" with an unknown `proofFileId`
  - THEN the answer is 422 FILE_NOT_FOUND
  - AND nothing is saved

## Sequence diagram

![Record who may sign for a patient](../pictures/add-representative.png)

```plantuml
@startuml add-representative
!include ../_style.puml
title Record who may sign for a patient

actor User
participant "Web app" as WebApp <<web>>
box "patients"
participant "Patient\nResource" as PatientResource <<resource>>
participant "Patient\nService" as PatientService <<service>>
participant "Patient\nRepository" as PatientRepository <<store>>
end box
box "files"
participant "File\nService" as FileService <<service>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : enters the person, their authority and who supplied it
WebApp -> PatientResource : POST /v1/patients/{patientId}/representatives
PatientResource -> PatientService : addRepresentative(ctx, patientId, newRepresentative)
PatientService -> PatientRepository : find(ctx, patientId)
PatientRepository --> PatientService : patient or nothing
PatientService -> FileService : exists(ctx, fileId)
FileService --> PatientService : yes or no
alt patient not found in this practice
  PatientResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else photo not found in this practice
  PatientResource --> WebApp : 422 FILE_NOT_FOUND
  WebApp --> User : asks for the photo again
else both found
  group one transaction
    PatientService -> PatientRepository : insertRepresentative(ctx, patientId, newRepresentative)
    PatientService -> AuditLog : record(ctx, event, subjectId)
  end
  PatientService --> PatientResource : representative
  PatientResource --> WebApp : 201 CREATED
  WebApp --> User : the representative on the patient's page
end
@enduml
```
