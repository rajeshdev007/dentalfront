# Give someone their own login

## Description

The owner adds a person, such as an assistant, and passes them a one-time link. That person sets their own password and phone code, so nobody shares a login.

**Who:** the practice owner, then the invited person  
**Permission:** USER_MANAGE to invite, PUBLIC to open and accept the link  
**Ends when:** the new person can sign in

### Rule: The invited person sets up their own login

- **Scenario: Invitation accepted**
  - WHEN the owner invites a user with `name` "Sam Test", `email` "sam@example.test", `role` "ASSISTANT"
  - AND the person opens the `link`
  - AND the person accepts with `password` "made-up-pass-2" and the right `code`
  - THEN the answer is 200 OK
  - AND the audit log has 1 "USER_INVITED" entry
  - AND the audit log has 1 "USER_ACTIVATED" entry
  - AND "sam@example.test" can sign in with the password "made-up-pass-2" as "ASSISTANT"

### Rule: One login for each email

Capital letters make no difference. Someone who has not accepted yet can be invited again, and only the newest link works.

- **Scenario: Email already used**
  - GIVEN a user "sam@example.test" with the password "made-up-pass-1"
  - WHEN the owner invites a user with `name` "Sam Test", `email` "Sam@Example.test", `role` "ASSISTANT"
  - THEN the answer is 409 EMAIL_IN_USE
- **Scenario: Invited again with a new link**
  - GIVEN the owner invites a user with `name` "Sam Test", `email` "sam@example.test", `role` "ASSISTANT"
  - WHEN the owner invites a user with `name` "Sam Test", `email` "sam@example.test", `role` "ASSISTANT"
  - AND the person opens the `link`
  - AND the person accepts with `password` "made-up-pass-2" and the right `code`
  - THEN the answer is 200 OK
  - AND the earlier link answers 410 INVITATION_GONE

### Rule: The link works once and for 7 days

- **Scenario: Link already used**
  - GIVEN the owner invites a user with `name` "Sam Test", `email` "sam@example.test", `role` "ASSISTANT"
  - AND the person opens the `link`
  - AND the person accepts with `password` "made-up-pass-2" and the right `code`
  - WHEN the person opens the `link`
  - THEN the answer is 410 INVITATION_GONE
- **Scenario: Link too old**
  - GIVEN the owner invites a user with `name` "Sam Test", `email` "sam@example.test", `role` "ASSISTANT"
  - AND 8 days have passed
  - WHEN the person opens the `link`
  - THEN the answer is 410 INVITATION_GONE
- **Scenario: Link gets too old while the page is open**
  - GIVEN the owner invites a user with `name` "Sam Test", `email` "sam@example.test", `role` "ASSISTANT"
  - AND the person opens the `link`
  - AND 8 days have passed
  - WHEN the person accepts with `password` "made-up-pass-2" and the right `code`
  - THEN the answer is 410 INVITATION_GONE

### Rule: A login needs a strong password and a working code

A password has at least 12 characters.

- **Scenario: Password too short**
  - GIVEN the owner invites a user with `name` "Sam Test", `email` "sam@example.test", `role` "ASSISTANT"
  - WHEN the person opens the `link`
  - AND the person accepts with `password` "short" and the right `code`
  - THEN the answer is 422 INVALID_SETUP
- **Scenario: Wrong code**
  - GIVEN the owner invites a user with `name` "Sam Test", `email` "sam@example.test", `role` "ASSISTANT"
  - WHEN the person opens the `link`
  - AND the person accepts with `password` "made-up-pass-2" and a wrong `code`
  - THEN the answer is 422 INVALID_SETUP

## Sequence diagram

![Give someone their own login](../pictures/invite-user.png)

```plantuml
@startuml invite-user
!include ../_style.puml
title Give someone their own login

actor Owner
actor Person
participant "Web app" as WebApp <<web>>
box "identity"
participant "User\nResource" as UserResource <<resource>>
participant "Invitation\nResource" as InvitationResource <<resource>>
participant "User\nService" as UserService <<service>>
participant "User\nRepository" as UserRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

Owner -> WebApp : enters the person's name, email and role
WebApp -> UserResource : POST /v1/users
UserResource -> UserService : invite(ctx, newUser)
UserService -> UserRepository : findByEmail(email)
UserRepository --> UserService : user or nothing
alt email already used by a login
  UserResource --> WebApp : 409 EMAIL_IN_USE
  WebApp --> Owner : says the email is taken
else email is free, or its invitation was never accepted
  group one transaction
    UserService -> UserRepository : insertInvited(ctx, userId, newUser, linkHash, codeSecret)
    UserService -> AuditLog : record(ctx, event, subjectId)
  end
  UserService --> UserResource : one-time link
  UserResource --> WebApp : 201 CREATED
  WebApp --> Owner : link to pass on
  Person -> WebApp : opens the link
  WebApp -> InvitationResource : POST /v1/invitations/lookup
  InvitationResource -> UserService : openInvitation(link)
  UserService -> UserRepository : findInvited(linkHash)
  UserRepository --> UserService : invited user or nothing
  alt link is used or too old
    InvitationResource --> WebApp : 410 INVITATION_GONE
    WebApp --> Person : asks them to get a new link
  else link is good
    UserService --> InvitationResource : code setup
    InvitationResource --> WebApp : 201 CREATED
    WebApp --> Person : QR code and password fields
    Person -> WebApp : sets a password, scans the QR code, enters the first code
    WebApp -> InvitationResource : PUT /v1/invitations/acceptance
    InvitationResource -> UserService : accept(acceptance)
    UserService -> UserRepository : findInvited(linkHash)
    UserRepository --> UserService : invited user or nothing
    alt link was used or got too old in the meantime
      InvitationResource --> WebApp : 410 INVITATION_GONE
      WebApp --> Person : asks them to get a new link
    else password is weak or code is wrong
      InvitationResource --> WebApp : 422 INVALID_SETUP
      WebApp --> Person : shows what to fix
    else setup is complete
      group one transaction
        UserService -> UserRepository : activate(userId, passwordHash)
        UserService -> AuditLog : recordSignIn(practiceId, email, event)
      end
      UserService --> InvitationResource : user
      InvitationResource --> WebApp : 200 OK
      WebApp --> Person : sign-in screen
    end
  end
end
@enduml
```
