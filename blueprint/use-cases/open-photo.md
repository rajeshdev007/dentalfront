# Open a photo

## Description

The user opens a stored photo or file. It is shown without being saved on the device.

**Who:** any signed-in user  
**Permission:** PATIENT_VIEW  
**Ends when:** the photo shows

### Rule: Every view is recorded

- **Scenario: Photo is opened**
  - GIVEN an uploaded photo "proof"
  - WHEN the user opens the photo "proof"
  - THEN the answer is 200 OK
  - AND the audit log has 1 "FILE_VIEWED" entry
- **Scenario: Photo of another practice**
  - GIVEN another practice's photo "other"
  - WHEN the user opens the photo "other"
  - THEN the answer is 404 NOT_FOUND

## Sequence diagram

![Open a photo](../pictures/open-photo.png)

```plantuml
@startuml open-photo
!include ../_style.puml
title Open a photo

actor User
participant "Web app" as WebApp <<web>>
box "files"
participant "File\nResource" as FileResource <<resource>>
participant "File\nService" as FileService <<service>>
participant "File\nStore" as FileStore <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : opens a photo
WebApp -> FileResource : GET /v1/files/{fileId}
FileResource -> FileService : open(ctx, fileId)
FileService -> FileStore : find(ctx, fileId)
FileStore --> FileService : file or nothing
alt not found in this practice
  FileResource --> WebApp : 404 NOT_FOUND
  WebApp --> User : "Not found"
else found
  FileService -> AuditLog : record(ctx, event, subjectId)
  FileService --> FileResource : file
  FileResource --> WebApp : 200 OK
  WebApp --> User : the photo
end
@enduml
```
