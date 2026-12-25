# Check every request

## Description

Every request except sign-in and invitations passes this check before it reaches a use case. It knows who is asking, limits them to their own practice, and locks the app when it has been left idle. The practice comes only from the sign-in, never from the request, so a record of another practice gets the same answer as one that does not exist.

**Who:** anyone using the app  
**Ends when:** the request goes on to its use case, or the user is told why not

### Rule: A sign-in is needed

The app locks after 15 minutes without use.

- **Scenario: Not signed in**
  - GIVEN nobody is signed in
  - WHEN the user opens the visits list
  - THEN the answer is 401 LOCKED
- **Scenario: Left idle**
  - GIVEN the user signed in and did nothing for 16 minutes
  - WHEN the user opens the visits list
  - THEN the answer is 401 LOCKED

### Rule: The role must allow it

The permissions of each role are listed in the [blueprint overview](../README.md).

- **Scenario: Assistant tries to sign a note**
  - GIVEN the assistant is signed in
  - AND a nursing home "Sunrise Care"
  - AND a patient "Ana Test" born "1941-03-02" at "Sunrise Care"
  - AND a visit to "Sunrise Care" on "2026-02-03" with "Ana Test"
  - AND "Ana Test" is marked "SEEN" on that visit
  - AND a draft note "Cleaning done" for "Ana Test"
  - WHEN the user signs the note for "Ana Test"
  - THEN the answer is 403 NOT_ALLOWED
  - AND the audit log has 1 "ACCESS_DENIED" entry
- **Scenario: Allowed**
  - GIVEN the hygienist is signed in
  - WHEN the user opens the visits list
  - THEN the answer is 200 OK

## Sequence diagram

![Check every request](../pictures/check-every-request.png)

```plantuml
@startuml check-every-request
!include ../_style.puml
title Check every request

actor User
participant "Web app" as WebApp <<web>>
box "identity"
participant "Auth\nFilter" as AuthFilter <<resource>>
participant "Request\nGuard" as RequestGuard <<service>>
participant "Session\nRepository" as SessionRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : does anything while signed in
WebApp -> AuthFilter : ANY /v1/**
AuthFilter -> RequestGuard : check(token, permission)
RequestGuard -> SessionRepository : findActive(token)
SessionRepository --> RequestGuard : session or nothing
alt no session, or idle too long
  AuthFilter --> WebApp : 401 LOCKED
  WebApp --> User : sign-in screen, with no patient data left on it
else role lacks the permission
  RequestGuard -> AuditLog : record(ctx, event, subjectId)
  AuthFilter --> WebApp : 403 NOT_ALLOWED
  WebApp --> User : "You don't have access to this"
else allowed
  RequestGuard -> SessionRepository : touch(token)
  RequestGuard --> AuthFilter : who is asking, their practice and role
  AuthFilter --> WebApp : 200 OK
  WebApp --> User : the answer of the use case
end
@enduml
```
