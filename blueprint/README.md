# Blueprint overview

Everything here has code. The rest of release 1 is described on the `release-1-blueprint` branch and waits for review.

## Use cases

1. **Sign in**
    - [Check every request](use-cases/check-every-request.md)
    - [Sign in](use-cases/sign-in.md)
    - [Sign out](use-cases/sign-out.md)
    - [Give someone their own login](use-cases/invite-user.md)
2. **Patients and locations**
    - [Add a patient](use-cases/add-patient.md)

[permissions.yaml](permissions.yaml) says who may do what.

## Classes

- [Sign-in and users](pictures/classes-identity.png)
- [Patients and locations](pictures/classes-patients.png)
- [Audit log](pictures/classes-audit.png)
- [Shared parts](pictures/classes-platform.png)

The [API spec](openapi/dentalfront.yaml) lists the endpoints and data. The [rules](RULES.md) say how code follows all of this.

## Known gaps

- **First owner.** Only an owner can invite people, and nothing creates the first owner yet.
- **Lost password or phone**, and removing a user, are not described yet.
- **Phone codes** can be used twice within their minute or so, and the keys behind them are not encrypted yet. Both must be closed before real data.
