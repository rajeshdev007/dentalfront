# Rules for turning the blueprint into code

Edit this file to change how code is written. Rules marked **build** fail the build when broken. Rules marked **review** depend on whoever writes or reviews the code. To make a review rule stricter, ask for a build check for it.

## What decides what

| Question | Decided by |
| --- | --- |
| What must happen, and what is an error | The rules and scenarios in `use-cases/` |
| Which calls happen, and in what order | The sequence diagram in the same use case |
| Endpoints, data fields and error answers | `openapi/dentalfront.yaml` |
| Interfaces, implementations and what each one uses | `class-diagram/`, one file per module |
| Anything none of them says | Nobody yet: ask, then add the answer to the blueprint |

## Changing something

1. **Blueprint first.** Change the blueprint, get it approved, then change the code. (review)
2. **No guessing.** If the blueprint is silent or contradicts itself, stop and ask. Do not fill the gap in code. (review)
3. **Smallest change.** Touch only the code that the blueprint change needs. Do not rewrite or reformat the rest. (review)
4. **Never weaken a check.** Do not edit a scenario, a diagram or `src/test` to make failing code pass. (review)
5. **Done means built.** Finish only when `mvn verify` passes. (review)

## Use cases

6. One file per use case: a Description with rules and scenarios, then a Sequence diagram. (build)
7. Every rule has at least one scenario. (build)
8. Every request field appears in a scenario. (build)
9. Every route through the diagram has a scenario that follows it. (build)
10. A scenario sentence that no test step understands is an error. Reuse existing sentences before adding a new one. (build, review)

## Generated code

11. Never edit or copy generated code. It is written to `target/` on every build. (review)
12. Never write an interface by hand. Add it to the API spec or the class diagram. (build, except in `platform`)
13. Generator and library versions stay pinned in `pom.xml`. (review)

## Implementations

14. Each interface has one implementation, as drawn. `Default…` for services, `Jdbi…` for the database, `…Resource` for endpoints. (build, names by review)
15. The constructor takes exactly the interfaces drawn as arrows, in the order drawn. (build, order by review)
16. No public method beyond those of the interface. (build)
17. Calls follow the sequence diagram exactly: same calls, same order, none extra. (build)
18. A resource only translates API data to internal data, calls its service, and translates the answer back. It holds no other logic. (review)
19. A refusal is a `ProblemException` with the status in the diagram and a code from the `ErrorCode` list in the API spec. That list holds exactly the codes the diagrams use. (build)
20. Everything a use case saves is in one transaction, with the audit entry last. (build, when drawn that way)
21. Every database statement names `practice_id`, taken from `ctx` and never from the request. The exceptions are `JdbiUserRepository` and `JdbiSessionRepository`, which find a person by email, link or session before the practice is known. (build for the first part)
22. No patient details in logs, error messages or web addresses. (review)
23. No new library without approval. (review)

## API data and internal data

24. API data classes end in `Dto` and are generated from the API spec. Internal data classes have no ending and are records or enums in the class diagram. (build)
25. API data classes are used only in resources. Services and repositories use internal data. The one exception is `ErrorCodeDto`, so that the list of codes exists once. (build)
26. A list of values that exists on both sides, such as `Payer`, has the same values. (build)
27. An optional value in a record may be null. Say so in the use case when it matters. (review)

## Reading the diagrams

28. `ANY /v1/**` stands for every request that needs a sign-in. Its steps are not repeated in the other diagrams. (build)
29. Calls inside another module's service are drawn in that module's own use case, not repeated. (review)
30. A request that does not fit the API spec is refused with 422 `INVALID_REQUEST` before the use case begins, even where the diagram does not draw it. (review)
31. A module uses another module only through its service, never through its repository. (review)
32. What each request needs is in `permissions.yaml`, and the use case's Permission line says the same. (build)
33. In a scenario, steps after GIVEN prepare, steps after WHEN are what the diagram must match, and steps after THEN check. Unless it says otherwise, the hygienist is signed in. (build)
34. Small tools that no use case names, such as password hashing, live in `platform`. (review)

## What stays free

Private helper names, wording of messages and SQL layout may differ between two runs. The behavior above may not.
