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
    deploy.sh          builds the app and runs it on a Mac; deploy/ and Dockerfile belong to it

## Build

Needs Java 17 and Maven.

    mvn verify         generates the interfaces, compiles, and checks the code against the blueprint
    sh demo/run.sh     applies each example in demo/ to a copy and shows whether the build passes

## Run it on a Mac

Set up once:

1. Turn on FileVault in System Settings > Privacy & Security.
2. In System Settings > Users & Groups, add a standard user with its own password, used only for DentalFront.
3. Install [Docker Desktop](https://docs.docker.com/desktop/setup/install/mac-install/). It may ask for an administrator.
4. Sign in to the Mac as the new user, open Docker Desktop, and get this code there.

Then, always as that user:

    ./deploy.sh         builds the code, checks it against the blueprint, and runs it
    ./deploy.sh start   runs the last build again, for example after a restart of the Mac
    ./deploy.sh stop    stops it; the data stays

The API is at https://localhost:8443, only from this Mac. `DENTALFRONT_PORT=9443 ./deploy.sh` uses another port. To try it:

    curl --cacert ~/.dentalfront/localhost.crt -X POST https://localhost:8443/v1/patients

It answers 401, because nobody is signed in.

How the data is protected:

- **Saved data:** the whole database file is encrypted with AES. It is in the Docker volume `dentalfront-data`.
- **The key:** made on the first run and kept in that user's Keychain as `dentalfront-data-key`. It is never in this
  folder, the image or the Docker settings. **Without it the data cannot be read by anyone, so keep a copy somewhere safe.**
- **Traffic:** HTTPS only, with a new certificate on every start.
- **Other users of the Mac** can reach the address while the app runs, but need a DentalFront sign-in.

`deploy/` holds everything that is particular to one's own computer. The cloud will need its own configuration and start
script there, a managed database, and a certificate from a public authority. The app itself stays the same.

## Not here yet

A first owner to sign in with, PostgreSQL (H2 stands in), backups, and screens. New versions cannot change the
tables of an existing database yet. Made-up patients only.
