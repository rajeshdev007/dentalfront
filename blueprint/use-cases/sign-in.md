# Sign in

## Description

A person signs in with their email, a password and a 6-digit code from an app on their phone.

**Who:** anyone with a login  
**Permission:** PUBLIC  
**Ends when:** the home screen opens, or the user is told that sign-in failed

### Rule: Both the password and the code are needed

The code must be entered within 10 minutes of the password.

- **Scenario: Right password and code**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - WHEN the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - AND the user enters the right `code`
  - THEN the answer is 200 OK
  - AND the audit log has 1 "SIGNED_IN" entry
  - AND the user can use the app
- **Scenario: Password alone is not enough**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - WHEN the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - AND the user enters a wrong `code`
  - THEN the answer is 401 CODE_FAILED
  - AND the audit log has 1 "CODE_FAILED" entry
  - AND the next request answers 401 LOCKED
- **Scenario: Code entered too late**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - WHEN the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - AND 11 minutes pass
  - AND the user enters the right `code`
  - THEN the answer is 401 SIGN_IN_FAILED

### Rule: A failed sign-in never says which part was wrong

- **Scenario: Wrong password**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - WHEN the user signs in with `email` "ana@example.test", `password` "wrong"
  - THEN the answer is 401 SIGN_IN_FAILED
  - AND the audit log has 1 "SIGN_IN_FAILED" entry
- **Scenario: Unknown email**
  - WHEN the user signs in with `email` "nobody@example.test", `password` "made-up-pass-1"
  - THEN the answer is 401 SIGN_IN_FAILED

### Rule: Five failures in a row lock the login for 15 minutes

Wrong passwords and wrong codes both count. A locked login gives the same answers as a wrong password or code.

- **Scenario: Locked after 5 wrong passwords**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - AND 5 failed sign-ins for "ana@example.test"
  - WHEN the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - THEN the answer is 401 SIGN_IN_FAILED
- **Scenario: Locked after 5 wrong codes**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - AND the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - AND the user enters a wrong code 5 times
  - WHEN the user enters the right `code`
  - THEN the answer is 401 CODE_FAILED
- **Scenario: The lock ends**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - AND 5 failed sign-ins for "ana@example.test"
  - AND 16 minutes have passed
  - WHEN the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - AND the user enters the right `code`
  - THEN the answer is 200 OK
- **Scenario: Failures not in a row**
  - GIVEN a user "ana@example.test" with the password "made-up-pass-1"
  - AND 4 failed sign-ins for "ana@example.test"
  - AND the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - AND the user enters the right `code`
  - AND 4 failed sign-ins for "ana@example.test"
  - WHEN the user signs in with `email` "ana@example.test", `password` "made-up-pass-1"
  - AND the user enters the right `code`
  - THEN the answer is 200 OK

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
alt unknown email, wrong password or locked login
  group one transaction
    SessionService -> UserRepository : countFailure(email)
    SessionService -> AuditLog : recordSignIn(practiceId, email, event)
  end
  SessionResource --> WebApp : 401 SIGN_IN_FAILED
  WebApp --> User : the same message in all three cases
else password is right
  SessionService -> SessionRepository : insertPending(userId, token)
  SessionService --> SessionResource : session waiting for the code
  SessionResource --> WebApp : 201 CREATED
  WebApp --> User : asks for the 6-digit code
  User -> WebApp : enters the code
  WebApp -> SessionResource : PUT /v1/sessions/current/code
  SessionResource -> SessionService : confirm(token, code)
  SessionService -> SessionRepository : findPending(token)
  SessionRepository --> SessionService : waiting session or nothing
  alt nobody entered a password in the last 10 minutes
    SessionResource --> WebApp : 401 SIGN_IN_FAILED
    WebApp --> User : asks for the password again
  else code is wrong or login is locked
    group one transaction
      SessionService -> UserRepository : countFailure(email)
      SessionService -> AuditLog : recordSignIn(practiceId, email, event)
    end
    SessionResource --> WebApp : 401 CODE_FAILED
    WebApp --> User : asks again
  else code is right
    group one transaction
      SessionService -> SessionRepository : activate(token)
      SessionService -> UserRepository : clearFailures(email)
      SessionService -> AuditLog : recordSignIn(practiceId, email, event)
    end
    SessionService --> SessionResource : session
    SessionResource --> WebApp : 200 OK
    WebApp --> User : home screen
  end
end
@enduml
```
