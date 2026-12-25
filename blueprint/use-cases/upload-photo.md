# Add a photo

## Description

The user takes a photo or picks a file, such as a signed form, a prescription or a proof of authority. The app stores it encrypted, and other use cases refer to it.

**Who:** any signed-in user  
**Permission:** FORM_EDIT  
**Ends when:** the photo can be attached

### Rule: Only pictures and PDFs up to 10 MB

- **Scenario: Photo is stored**
  - WHEN the user uploads a photo with `mediaType` "image/jpeg" and 1 MB of `content`
  - THEN the answer is 201 CREATED
  - AND the audit log has 1 "FILE_ADDED" entry
- **Scenario: Wrong kind of file**
  - WHEN the user uploads a photo with `mediaType` "text/html" and 1 MB of `content`
  - THEN the answer is 422 INVALID_FILE
  - AND nothing is saved
- **Scenario: Too large**
  - WHEN the user uploads a photo with `mediaType` "image/jpeg" and 11 MB of `content`
  - THEN the answer is 422 INVALID_FILE
  - AND nothing is saved

## Sequence diagram

![Add a photo](../pictures/upload-photo.png)

```plantuml
@startuml upload-photo
!include ../_style.puml
title Add a photo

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

User -> WebApp : takes a photo
WebApp -> FileResource : POST /v1/files
FileResource -> FileService : add(ctx, newFile)
alt wrong kind of file, or too large
  FileResource --> WebApp : 422 INVALID_FILE
  WebApp --> User : says what is allowed
else allowed
  group one transaction
    FileService -> FileStore : save(ctx, fileId, newFile)
    FileService -> AuditLog : record(ctx, event, subjectId)
  end
  FileService --> FileResource : file id
  FileResource --> WebApp : 201 CREATED
  WebApp --> User : the photo, ready to attach
end
@enduml
```
