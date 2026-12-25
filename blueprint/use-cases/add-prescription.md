# Add a prescription

## Description

From 18 months after a patient's first service, a hygienist in alternative practice needs a dentist's or physician's written verification of an exam, including a prescription. The user records it with a photo.

**Who:** any signed-in user  
**Permission:** MEDICAL_EDIT  
**Ends when:** the prescription and its last valid day show on the patient

### Rule: Every detail is saved

- **Scenario: Prescription is added**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "prescription"
  - WHEN the user adds a prescription for "Ana Test" with `prescriberName` "Dr. Example", `examDate` "2026-01-10", `validUntil` "2027-01-10", `fileId` "prescription"
  - THEN the answer is 201 CREATED
  - AND the saved prescription has `prescriberName` "Dr. Example", `examDate` "2026-01-10", `validUntil` "2027-01-10", `fileId` "prescription"
  - AND the audit log has 1 "PRESCRIPTION_ADDED" entry
- **Scenario: Patient of another practice**
  - GIVEN another practice's patient "Other Person"
  - WHEN the user adds a prescription for "Other Person"
  - THEN the answer is 404 NOT_FOUND

### Rule: A prescription is valid for at most 2 years

- **Scenario: Valid for too long**
  - GIVEN a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND an uploaded photo "prescription"
  - WHEN the user adds a prescription for "Ana Test" with `prescriberName` "Dr. Example", `examDate` "2026-01-10", `validUntil` "2028-01-11", `fileId` "prescription"
  - THEN the answer is 422 INVALID_PRESCRIPTION
  - AND nothing is saved

## Sequence diagram

![Add a prescription](../pictures/add-prescription.png)

```plantuml
@startuml add-prescription
!include ../_style.puml
title Add a prescription

actor User
participant "Web app" as WebApp <<web>>
box "medical"
participant "Prescription\nResource" as PrescriptionResource <<resource>>
participant "Prescription\nService" as PrescriptionService <<service>>
participant "Prescription\nRepository" as PrescriptionRepository <<store>>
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

User -> WebApp : enters the prescriber and dates
WebApp -> PrescriptionResource : POST /v1/patients/{patientId}/prescriptions
PrescriptionResource -> PrescriptionService : add(ctx, patientId, newPrescription)
PrescriptionService -> PatientService : find(ctx, patientId)
PatientService --> PrescriptionService : patient or nothing
PrescriptionService -> FileService : exists(ctx, fileId)
FileService --> PrescriptionService : yes or no
alt patient not found in this practice
  PrescriptionResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else photo not found, or valid for more than 2 years
  PrescriptionResource --> WebApp : 422 INVALID_PRESCRIPTION
  WebApp --> User : shows what to fix
else valid
  group one transaction
    PrescriptionService -> PrescriptionRepository : insert(ctx, patientId, newPrescription)
    PrescriptionService -> AuditLog : record(ctx, event, subjectId)
  end
  PrescriptionService --> PrescriptionResource : prescription
  PrescriptionResource --> WebApp : 201 CREATED
  WebApp --> User : the last valid day on the patient
end
@enduml
```
