# Sign out

## Description

A person ends their session on this device.

**Who:** any signed-in user  
**Permission:** SIGNED_IN  
**Ends when:** the sign-in screen shows

### Rule: Signing out ends the session

- **Scenario: Signed out**
  - GIVEN the hygienist is signed in
  - WHEN the user signs out
  - THEN the answer is 200 OK
  - AND the audit log has 1 "SIGNED_OUT" entry
  - AND the next request answers 401 LOCKED

## Sequence diagram

![Sign out](../pictures/sign-out.png)

```plantuml
@startuml sign-out
!include ../_style.puml
title Sign out

actor User
participant "Web app" as WebApp <<web>>
box "identity"
participant "Session\nResource" as SessionResource <<resource>>
participant "Session\nService" as SessionService <<service>>
participant "Session\nRepository" as SessionRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : taps "Sign out"
WebApp -> SessionResource : DELETE /v1/sessions/current
SessionResource -> SessionService : end(ctx, token)
group one transaction
  SessionService -> SessionRepository : end(token)
  SessionService -> AuditLog : record(ctx, event, subjectId)
end
SessionResource --> WebApp : 200 OK
WebApp --> User : sign-in screen
@enduml
```
