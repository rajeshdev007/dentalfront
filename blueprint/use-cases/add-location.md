# Add a location

## Description

The user adds a nursing home or a patient's home, with its address and contact person. An office can be stored too, for a later release.

**Who:** any signed-in user  
**Permission:** PATIENT_EDIT  
**Ends when:** the location can be chosen for patients and visits

### Rule: Every detail is saved

- **Scenario: Nursing home is added**
  - WHEN the user adds a location with `kind` "NURSING_HOME", `name` "Sunrise Care", `address` "1 Test Street", `contactName` "Pat Example", `contactPhone` "555-0100"
  - THEN the answer is 201 CREATED
  - AND the saved location has `kind` "NURSING_HOME", `name` "Sunrise Care", `address` "1 Test Street", `contactName` "Pat Example", `contactPhone` "555-0100"
  - AND the audit log has 1 "LOCATION_ADDED" entry
- **Scenario: Address is missing**
  - WHEN the user adds a location with `kind` "NURSING_HOME", `name` "Sunrise Care"
  - THEN the answer is 422 INVALID_REQUEST
  - AND nothing is saved

## Sequence diagram

![Add a location](../pictures/add-location.png)

```plantuml
@startuml add-location
!include ../_style.puml
title Add a location

actor User
participant "Web app" as WebApp <<web>>
box "patients"
participant "Location\nResource" as LocationResource <<resource>>
participant "Location\nService" as LocationService <<service>>
participant "Location\nRepository" as LocationRepository <<store>>
end box
box "audit"
participant "Audit\nLog" as AuditLog <<api>>
end box

User -> WebApp : enters the kind, name, address and contact
WebApp -> LocationResource : POST /v1/locations
alt a required field is missing
  LocationResource --> WebApp : 422 INVALID_REQUEST
  WebApp --> User : shows what to fix
else complete
  LocationResource -> LocationService : add(ctx, newLocation)
  group one transaction
    LocationService -> LocationRepository : insert(ctx, locationId, newLocation)
    LocationService -> AuditLog : record(ctx, event, subjectId)
  end
  LocationService --> LocationResource : location
  LocationResource --> WebApp : 201 CREATED
  WebApp --> User : the new location
end
@enduml
```
