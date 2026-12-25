# Blueprint overview

Release 1: a nursing home visit without paper. Only **Add a patient** has code so far. The rest is waiting for review, so the build on this branch fails until that code is written.

## Use cases

Listed in the order they would be built.

1. **Sign in**
    - [Check every request](use-cases/check-every-request.md)
    - [Sign in](use-cases/sign-in.md)
    - [Sign out](use-cases/sign-out.md)
    - [Give someone their own login](use-cases/invite-user.md)
2. **Patients and locations**
    - [Add a location](use-cases/add-location.md)
    - [Add a patient](use-cases/add-patient.md)
    - [Open a patient](use-cases/open-patient.md)
    - [Change a patient's details](use-cases/update-patient.md)
    - [Move a patient](use-cases/move-patient.md)
    - [Record who may sign for a patient](use-cases/add-representative.md)
    - [Search](use-cases/search.md)
    - [Open a nursing home](use-cases/open-nursing-home.md)
3. **Medical summary**
    - [View and change the medical summary](use-cases/update-medical-summary.md)
    - [Mark the medical summary as reviewed](use-cases/review-medical-summary.md)
    - [Add a prescription](use-cases/add-prescription.md)
    - [Add a photo](use-cases/upload-photo.md)
    - [Open a photo](use-cases/open-photo.md)
4. **Plan a visit**
    - [Plan a visit](use-cases/plan-visit.md)
    - [List visits](use-cases/list-visits.md)
    - [Open a visit and see who is ready](use-cases/open-visit.md)
    - [Mark a patient seen, not seen or refused](use-cases/mark-patient.md)
5. **Visit notes**
    - [Open a note](use-cases/open-note.md)
    - [Write a note](use-cases/write-note.md)
    - [Sign a note](use-cases/sign-note.md)
    - [Correct a signed note](use-cases/correct-note.md)
6. **Forms**
    - [Attach a signed paper form](use-cases/attach-signed-form.md)
    - [Sign a form on the screen](use-cases/sign-form-on-screen.md)
    - [See a patient's forms](use-cases/list-patient-forms.md)
    - [Fill the medical summary from a form](use-cases/apply-medical-history.md)
    - [Record why a HIPAA form was not signed](use-cases/record-unsigned-form.md)

## Who may do what

**Not confirmed:** what the assistant may do is a proposal.

| Permission | Owner | Hygienist | Assistant |
| --- | --- | --- | --- |
| PATIENT_VIEW: see patients, visits, notes and forms | Yes | Yes | Yes |
| PATIENT_EDIT: add and change patients and locations | Yes | Yes | Yes |
| MEDICAL_EDIT: change the medical summary, add prescriptions | Yes | Yes | Yes |
| MEDICAL_REVIEW: confirm the medical summary was read | Yes | Yes | No |
| VISIT_EDIT: plan visits, mark patients | Yes | Yes | Yes |
| NOTE_DRAFT: write draft notes | Yes | Yes | Yes |
| NOTE_SIGN: sign and correct notes | Yes | Yes | No |
| FORM_EDIT: add photos and forms | Yes | Yes | Yes |
| USER_MANAGE: invite people | Yes | No | No |

The owner is assumed to be a hygienist too.

## Classes

- [Sign-in and users](pictures/classes-identity.png)
- [Patients and locations](pictures/classes-patients.png)
- [Medical summary and prescriptions](pictures/classes-medical.png)
- [Photos and files](pictures/classes-files.png)
- [Visits](pictures/classes-visits.png)
- [Visit notes](pictures/classes-notes.png)
- [Forms](pictures/classes-forms.png)
- [Audit log](pictures/classes-audit.png)
- [Shared parts](pictures/classes-platform.png)

The [API spec](openapi/dentalfront.yaml) lists the endpoints and data. The [rules](RULES.md) say how code follows all of this.

## Assumptions to confirm

- **Missing forms warn, not block.** A patient who is not ready can still be seen.
- **Signers.** Nursing home staff can supply a medical history but cannot sign the consent or HIPAA form. A healthcare attorney should confirm this.
- **Limits.** The app locks after 15 minutes idle, five wrong passwords lock a login for 15 minutes, invitations last 7 days, passwords have at least 12 characters, and photos are up to 10 MB.
- **Form questions** are placeholders until the blank paper forms are available.

## Known gaps

- **Patients at a private home.** "Add a patient" does not ask for the homebound reason yet. Today the user would add the reason with "Move a patient".
- **Logins.** Resetting a lost password or phone, removing a user, and creating the first owner are not described yet.
- **Planned visits.** Changing or cancelling one is not described yet.
