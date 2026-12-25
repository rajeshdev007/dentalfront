# DentalFront

A service for a dental hygiene practice. The blueprint decides what the code does.

    blueprint/
      use-cases/       one file each: description with rules and scenarios, then a sequence diagram
      openapi/         endpoints and data fields
      class-diagram/   one file per module: interfaces, their implementations and internal data
      pictures/        the diagrams as pictures, redrawn by the build
      permissions.yaml who may do what; the app reads it when it starts
      RULES.md         how the blueprint is turned into code; edit it to change that
    src/main/          the implementations, written by Claude
    src/test/          runs every scenario and compares the calls with the diagrams
    tools/             generates the Java interfaces from the class diagram

## Build

Needs Java 17 and Maven.

    mvn verify         generates the interfaces, compiles, and checks the code against the blueprint
    sh demo/run.sh     applies each example in demo/ to a copy and shows whether the build passes

## Not here yet

A first owner to sign in with, PostgreSQL (an in-memory database stands in) and screens. Made-up patients only.
