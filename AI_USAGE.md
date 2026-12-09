# AI usage

## Tool

**Claude Code** (Anthropic), used in the Claude desktop app, on this repository.

## How I used it

I ran the work and used Claude to write the code. I decided what to build, in what order, and how each
requirement should be solved. Claude turned each of those decisions into code, Flyway migrations and code comments.

- **The order:** the five plain endpoints first, then the rules in the brief's order of importance:
  the balance rule, duplicates, tenant separation, then the webhook. I gave one step at a time and moved on
  only after the previous one worked. I kept the plan and the status of each step.
- **The rules I set for the generated code:**
  - The entities hold **only the fields the brief describes**. Any extra column (`reverses_entry_id`, `idempotency_key`,
    `tenant_id`, the `payment_events` table) had to be justified first and was added only after I agreed.
  - Spring Boot **3.x**, as the brief requires, and the database name I chose.
- **Checking:** I checked every step against the running service (Postman and curl) and the four required tests,
  and read the code before accepting it.
- **Explaining options:** for the bigger choices (idempotency, tenant separation, the webhook flow) I had Claude
  set out the options with their trade-offs, then I made the call. The reasons are in the README.

## What I corrected or threw away

| What the AI produced | What I did |
|---|---|
| `GET` returned `"10000.0000"` while `POST` returned `"10000.00"` | Caught while testing; fixed with one formatting rule for all amounts. |
| An idempotency race handled with `TransactionTemplate` and a re-read in a second transaction | Discarded. Plain `@Transactional` plus 409 for the losing request gives the same guarantee (the unique key), with much less code to explain. |
| An extra entity listener and composite foreign keys for tenant separation | Removed to keep it simple; the `@TenantId` approach and the tests cover the requirement. |
| Relying on `@TenantId` for every read | Tested it before relying on it: another tenant could read and even reverse an entry through `findById`. Fixed by overriding `findById` with a JPQL query. The required tenant test now covers it. |
| A webhook service with custom update queries, a failure-recording method and a `last_error` column | Simplified to a straight top-to-bottom flow: check signature, validate, skip duplicates, save the event, create the entry; errors go to the log. Same guarantees. |
| A broader test suite | Limited to the four tests the brief requires. |

## What I take responsibility for

All design decisions in the README are mine and I can explain each one, including where the design can still be defeated.
I read every generated file, checked every step by running it, and rejected or changed output wherever it did not match
the brief or my approach.
