# Sign in

## Description

A person signs in with their email, a password and a 6-digit code from an app on their phone.

**Who:** anyone with a login  
**Ends when:** the home screen opens, or the user is told that sign-in failed

### Rule: Both the password and the code are needed

- **Scenario: Right password and code**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - WHEN the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - AND the user enters the right `code`
  - THEN the answer is 200 OK
  - AND the audit log has 1 "SIGNED_IN" entry
- **Scenario: Wrong code**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - WHEN the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - AND the user enters a wrong `code`
  - THEN the answer is 401 CODE_FAILED
  - AND the audit log has 1 "CODE_FAILED" entry

### Rule: A failed sign-in never says which part was wrong

Five failures in a row lock the account for 15 minutes.

- **Scenario: Wrong password**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - WHEN the user signs in with `email` "ana@example.test", `password` "wrong"
  - THEN the answer is 401 SIGN_IN_FAILED
  - AND the audit log has 1 "SIGN_IN_FAILED" entry
- **Scenario: Unknown email**
  - WHEN the user signs in with `email` "nobody@example.test", `password` "made-up-pass-1"
  - THEN the answer is 401 SIGN_IN_FAILED
- **Scenario: Locked after 5 failures**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - AND 5 failed sign-ins for "ana@example.test"
  - WHEN the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - THEN the answer is 401 SIGN_IN_FAILED

## Sequence diagram

![Sign in](../pictures/sign-in.png)

```plantuml
@startuml sign-in
!include ../_style.puml
title Sign in

actor User
participant "Web app" as WebApp <<web>>
box "identity"
participant "Session\nResource" as SessionResource <<resource>>
participant "Session\nService" as SessionService <<service>>
participant "User\nRepository" as UserRepository <<store>>
participant "Session\nRepository" as SessionRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : enters email and password
WebApp -> SessionResource : POST /v1/sessions
SessionResource -> SessionService : start(email, password)
SessionService -> UserRepository : findByEmail(email)
UserRepository --> SessionService : user or nothing
alt unknown email, wrong password or locked account
  SessionService -> UserRepository : countFailure(email)
  SessionService -> AuditLog : recordSignIn(email, event)
  SessionResource --> WebApp : 401 SIGN_IN_FAILED
  WebApp --> User : the same message in all three cases
else password is right
  SessionService -> SessionRepository : insertPending(userId)
  SessionService --> SessionResource : session waiting for the code
  SessionResource --> WebApp : 201 CREATED
  WebApp --> User : asks for the 6-digit code
  User -> WebApp : enters the code
  WebApp -> SessionResource : PUT /v1/sessions/current/code
  SessionResource -> SessionService : confirm(token, code)
  SessionService -> SessionRepository : findPending(token)
  SessionRepository --> SessionService : waiting session or nothing
  alt code is wrong or too late
    SessionService -> UserRepository : countFailure(email)
    SessionService -> AuditLog : recordSignIn(email, event)
    SessionResource --> WebApp : 401 CODE_FAILED
    WebApp --> User : asks again
  else code is right
    group one transaction
      SessionService -> SessionRepository : activate(token)
      SessionService -> UserRepository : clearFailures(email)
      SessionService -> AuditLog : recordSignIn(email, event)
    end
    SessionService --> SessionResource : session
    SessionResource --> WebApp : 200 OK
    WebApp --> User : home screen
  end
end
@enduml
```
