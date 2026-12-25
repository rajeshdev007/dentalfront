# Check every request

## Description

Every request except signing in and opening an invitation passes this check before it reaches a use case. It knows who is asking, limits them to their own practice, and locks the app when it has been left idle. The practice comes only from the sign-in, never from the request, so a record of another practice gets the same answer as one that does not exist.

**Who:** anyone using the app  
**Ends when:** the request goes on to its use case, or the user is told why not

### Rule: A sign-in is needed

The app locks after 15 minutes without use. Every use starts the 15 minutes again.

- **Scenario: Not signed in**
  - GIVEN nobody is signed in
  - WHEN the user adds "Ana Test" born "1941-03-02" at an unknown location
  - THEN the answer is 401 LOCKED
- **Scenario: Left idle**
  - GIVEN the hygienist is signed in
  - AND a nursing home "Sunrise Care"
  - AND 16 minutes have passed
  - WHEN the user adds "Ana Test" born "1941-03-02" at "Sunrise Care"
  - THEN the answer is 401 LOCKED
  - AND the practice has 0 patients
- **Scenario: Still in use**
  - GIVEN the hygienist is signed in
  - AND a nursing home "Sunrise Care"
  - AND 10 minutes have passed
  - AND a patient "Ben Test" born "1938-07-21" at "Sunrise Care"
  - AND 10 minutes have passed
  - WHEN the user adds "Ana Test" born "1941-03-02" at "Sunrise Care"
  - THEN the answer is 201 CREATED

### Rule: The role must allow it

What each role may do, and what each request needs, is listed in [permissions.yaml](../permissions.yaml).

- **Scenario: Assistant tries to invite someone**
  - GIVEN the assistant is signed in
  - WHEN the assistant invites a user with `name` "Sam Test", `email` "sam@example.test", `role` "OWNER"
  - THEN the answer is 403 NOT_ALLOWED
  - AND the audit log has 1 "ACCESS_DENIED" entry
  - AND there is no login for "sam@example.test"
- **Scenario: Allowed**
  - GIVEN the assistant is signed in
  - AND a nursing home "Sunrise Care"
  - WHEN the user adds "Ana Test" born "1941-03-02" at "Sunrise Care"
  - THEN the answer is 201 CREATED

## Sequence diagram

![Check every request](../pictures/check-every-request.png)

```plantuml
@startuml check-every-request
!include ../_style.puml
title Check every request

actor User
participant "Web app" as WebApp <<web>>
box "platform"
participant "Auth\nFilter" as AuthFilter <<resource>>
end box
box "identity"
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
  WebApp --> User : the use case goes on and gives the answer
end
@enduml
```
