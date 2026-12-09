# Ledger Service

Ledger Service is a multi-tenant accounting service for recording
journal entries. Every entry must balance, duplicate requests must not
create duplicate entries, and a tenant must never be able to access
another tenant's data. Once an entry has been posted, it cannot be
edited or deleted. Payment-provider webhooks are also handled so that
the same payment is not booked more than once.

**Technology stack:** Java 17, Spring Boot 3.3.5, Spring Data JPA,
Hibernate 6, MySQL 8, Flyway and Maven.

## Contents

1.  Running the application and tests
2.  Main design decisions
3.  Assumptions made where the requirements were unclear
4.  Improvements I would make with more time
5.  Features I intentionally left out

------------------------------------------------------------------------

## 1. Running the application and tests

### Prerequisites

You need Java 17 or later and a local MySQL 8 server. Docker is not
required.

### Start the application

Open PowerShell in the project folder. Set your MySQL credentials in application.yaml and
start the service:

.\mvnw.cmd spring-boot:run

The application starts at http://localhost:8080.

If the `ledger` database does not already exist, the JDBC URL creates
it. Flyway then applies the database migrations from
`src/main/resources/db/migration` (V1).

### Run the tests

From the project folder, run:
 powershell --> .\mvnw.cmd test

The tests connect to the same local MySQL server but use a separate
database named `ledger_service_test`. They do not use or modify the
`ledger` database.

The expected result is five passing tests: the four behaviour tests
required by the brief, plus Spring's `contextLoads` test. Maven should
finish with `BUILD SUCCESS`.

### Try the API manually

Every API request must include the `X-Tenant-Id` header. Requests that
create a journal entry must also include an `Idempotency-Key`.

Create a journal entry:
List entries for a date range:
Get one entry:
Reverse an entry:
Check an account balance:

### Test the payment webhook

The payment webhook is available at `POST /api/v1/webhooks/payments`. It
requires a valid `X-Signature` header. The following PowerShell scripts
generate correctly signed requests, similar to the requests a payment
provider would send.

you can find the script inside scripts folder 

Send a notification:

powershell -ExecutionPolicy Bypass -File scripts\send-webhook.ps1

Run all webhook checks:

``` powershell
powershell -ExecutionPolicy Bypass -File scripts\test-webhook.ps1
```

Errors follow Spring's `ProblemDetail` format (RFC 7807), with `title`,
`status`, `detail` and `instance` fields. Validation errors also include
an `errors` list.

------------------------------------------------------------------------

## 2. Main design decisions

The four areas:
preventing duplicate entries, keeping tenant data separate, handling money accurately and processing payment webhooks safely. I have explained those first, followed by the other important design choices.

2.1 Preventing duplicate journal entries

Implementation:  Every create request must include an `Idempotency-Key` header. The database enforces UNIQUE (tenant_id, idempotency_key).

Why I chose this approach:

-   The key is mandatory. If it were optional, a client could accidentally leave it out and create duplicate entries. Preventing
    duplicates is one of the main requirements, so I did not want to
    rely on clients remembering an optional header.
-   The database constraint is the final protection. The service checks
    whether the key already exists before inserting, but a check
    followed by an insert is not enough on its own. Two requests can
    check at almost the same time and both find no existing entry. The
    unique constraint closes that gap, even when requests reach
    different application instances. A Java lock would only protect one
    instance.
-   If two identical requests arrive together, both may initially find
    no entry. One insert succeeds; MySQL makes the other wait on the
    unique key. Once the first transaction commits, the second insert
    fails with a duplicate-key error. The losing request receives **409
    Conflict** and saves nothing. If the client retries, the service
    finds the saved entry and returns **200** with that entry.
-   The response tells the client exactly what happened:
    -   The first successful request returns **201 Created**.
    -   A retry with the same key and same body returns **200 OK** with
        the original entry.
    -   Reusing the key with a different body returns **422
        Unprocessable Entity**. Returning the old entry in that case
        could mislead the client into thinking the new request was
        saved. The service compares the saved entry with the incoming
        request, so it does not need a separate request-hash column.
-   Reversals are protected separately by `UNIQUE (reverses_entry_id)`,
    which allows only one reversal for an original entry.

2.2 Keeping tenant data separate

A developer forgets to add a tenant condition to a query. To support that, application queries do not manually add tenant conditions. Tenant filtering is handled centrally by Hibernate.

**How it works:**

-   `TenantFilter` reads `X-Tenant-Id` for every `/api/` request, before
    the controller runs. It accepts letters, numbers and hyphens, with a
    maximum length of 64 characters. A missing or invalid header results
    in **400 Bad Request**.
-   The filter stores the tenant ID in `TenantContext`, which uses a
    `ThreadLocal`. It clears the context when the request finishes so
    that a reused server thread cannot accidentally retain the previous
    request's tenant.
-   Both entities have a `@TenantId` field, and
    `TenantIdentifierResolver` supplies Hibernate with the current
    tenant. Hibernate then adds `tenant_id = ?` to JPQL queries, derived
    repository queries and `@Query` methods. It also sets `tenant_id`
    when records are inserted.
-   This means a developer adding a normal repository query later does
    not have to remember to add a tenant condition.
-   The tenant ID has a getter but no setter, so application code cannot
    set it directly.
-   The resolver fails closed. If no tenant is present, it returns a
    placeholder value that cannot be a real tenant ID. A request without
    a tenant therefore sees no tenant data rather than all tenant data.
-   If a tenant requests another tenant's entry, the API returns **404
    Not Found**, just as it would for an entry that does not exist. This
    avoids confirming that another tenant's entry is present.
-   During testing, I found an important limitation: `@TenantId` does
    not filter primary-key lookups made through `findById`, because the
    default implementation uses `entityManager.find`. That meant tenant
    B could potentially read or reverse tenant A's entry. I overrode
    `findById` to use a JPQL query, which Hibernate does filter. The
    tenant-isolation test covers this case.

Remaining ways tenant filtering could be bypassed:**

-   Native SQL, `JdbcTemplate` and `@Query(nativeQuery = true)` are not
    automatically filtered by Hibernate.
-   Primary-key lookups through `getReferenceById` or
    `entityManager.find` have the same limitation described above.
-   Code that runs outside an HTTP request and does not set a tenant
    will use the placeholder tenant. It will see no normal tenant data,
    and a save could use that placeholder. The webhook and its retry job
    explicitly set the tenant from the signed event.

2.3 Representing money accurately

Implementation: Amounts use `DECIMAL(19,4)` in MySQL, `BigDecimal`in Java and strings in JSON, for example `"10000.00"`.
Why:
-   Decimal types represent financial values exactly. A Java `double`
    cannot represent values such as `0.10` exactly, which can cause
    small errors to build up when amounts are added.
-   JSON amounts are strings so that clients do not accidentally parse
    them as floating-point numbers and lose precision before the service
    receives them.
-   I use `BigDecimal.compareTo()` when comparing totals. For example,
    `new BigDecimal("10.0").equals(new BigDecimal("10.00"))` returns
    `false` because the scales differ, even though the values are
    numerically equal.
-   Four decimal places provide more precision than paise or cents. The
    column allows 15 digits before the decimal point, which is more than
    enough for the entries in this exercise.
-   Amounts with more than four decimal places are rejected with **400
    Bad Request**. They are not silently rounded, because rounding would
    change the recorded value.

2.4 Processing payment webhooks safely

The webhook endpoint is `POST /api/v1/webhooks/payments`. It handles the main cases in the following order.

1. Verify that the request is genuine.

-   The endpoint receives the body as raw bytes using
    `@RequestBody byte[]`. It calculates the HMAC-SHA256 signature over
    those exact bytes. Parsing and serialising the body again could
    change its contents and cause the signature check to be incorrect.
-   The signature is compared using `MessageDigest.isEqual`, which
    performs a constant-time comparison.
-   If the signature is missing or incorrect, the service returns **401
    Unauthorized**. This check happens first, before the request is
    processed or anything is saved.

2. Read and validate the body.

After the signature is valid, the service parses the body and checks its fields. An invalid body receives **400 Bad Request**.

3. Handle repeated notifications.
Every valid notification is first stored in the `payment_events` inbox table.

-   If the `event_id` has already been stored, the endpoint returns
    **200** with the status `DUPLICATE`.
-   The database has `UNIQUE (event_id)` as the final protection. If two
    deliveries arrive together and both pass the initial lookup, only
    one can be inserted.
-   The journal entry uses the idempotency key `payment:<eventId>`. This
    reuses the duplicate protection and prevents the same payment from being booked twice, 
	including during retries.

4. Create the journal entry.

The service creates the entry using the fixed account codes: debit `1000-BANK` and credit `4000-SALES`. A successfully processed notification returns **200** with the status `PROCESSED`.

Recovering from failures:

-   If the event is saved but journal-entry creation fails, the event
    remains in the `RECEIVED` state. The error is logged, and the
    provider receives 200 with `ACCEPTED`.
-   `PaymentEventRetryJob` runs every minute. It looks for events that
    have remained in `RECEIVED` for more than one minute and tries to
    create their journal entries.
-   The retry is safe to run more than once because the journal entry
    uses the same idempotency key.
-   This approach ensures the notification is stored in our database
    before we acknowledge it. If an event cannot be booked yet, it
    remains visible in `payment_events` with the `RECEIVED` status
    instead of disappearing silently.

Tenant handling:
The payment provider does not send `X-Tenant-Id`.
The tenant ID comes from the signed webhook body. The `payment_events`
table intentionally does not use `@TenantId`, because it is a system
inbox that the retry job needs to read across tenants.

2.5 Checking that debits and credits balance

The balance check lives in `JournalEntryService.saveBalanced()`. This is
the common method used before saving any journal entry, whether it comes
from an API request, a reversal or a webhook payment.

I put the check in the service rather than only in the request DTO
because reversals and webhook payments do not use that DTO. They still
need to follow the same accounting rule.

I also did not put the full check in the database. A MySQL `CHECK`
constraint cannot compare the totals across several line rows belonging
to one entry.

If debits and credits do not balance, the service returns **422
Unprocessable Entity** and saves nothing.


2.6 Immutability and reversals

To correct an entry, the service creates a new reversal entry. It uses
the same lines but swaps debits and credits. The new record stores the
original entry ID in `reverses_entry_id`; the original entry remains
unchanged.

An entry can only be reversed once. A second reversal request returns
**409 Conflict** and includes the ID of the existing reversal. Reversing
twice would cancel the entry twice and could make the balance incorrect,
so the service refuses the second request rather than silently ignoring
it.

The database enforces `UNIQUE (reverses_entry_id)`, which also prevents
two simultaneous reversal requests from both succeeding.

2.7 Tests and the behaviour they cover

The four required behaviour tests run through the real HTTP API using
MockMvc, including the tenant filter, and connect to a real MySQL
database. They are in `RequiredBehaviourTests`.

  ------------------------------------------------------------------------------------
  Requirement                         Test and expected result
  ----------------------------------- ------------------------------------------------
  Reject an unbalanced entry          `unbalancedEntryIsRejected`: returns 422, and
                                      the tenant has no entries afterwards.

  Do not create an entry twice for    `sameRequestTwiceCreatesOneEntry`: returns 201
  the same request                    first and 200 on retry with the same ID; only
                                      one entry exists.

  Prevent one tenant from accessing   `tenantCannotReachAnotherTenantsData`: GET and
  another tenant's data               reverse return 404; the list is empty and the
                                      balance is 0.00. The owner's data remains
                                      unchanged.

  Do not book the same payment        `samePaymentNotificationTwiceCreatesOneEntry`:
  notification twice                  first returns `PROCESSED`, second returns
                                      `DUPLICATE`; only one entry exists.
  ------------------------------------------------------------------------------------


3. Assumptions made where the requirements were unclear

I made the following choices where the brief did not specify exact behaviour:

-   Account codes: Account codes are plain strings. There is no
    chart-of-accounts module. If an account has no journal lines, its
    balance is `0.00` rather than a 404 response.
-   Balance calculation: The balance is total debits minus total
    credits. The `asOf` date is inclusive, so entries dated on that day
    are included.
-   Reversals:
    -   A reversal is dated on the day the correction is made, using the
        current UTC date. Its description is `Reversal of entry {id}`.
    -   The reversal endpoint does not need a request body.
    -   Reversing a reversal is allowed; it creates another journal
        entry.
-   Webhook entries: The journal entry date comes from the payment's
    `settledAt` value, interpreted in UTC. The currency is stored but
    not converted, because the brief assumes one currency per tenant.
    Payment event IDs are unique across all tenants.
-   Time handling:
    -   `posted_at`, `received_at` and `settled_at` are stored.
    -   Java uses `Instant` for these values, and the API returns them
        in UTC with the `Z` suffix, which is a common format for JSON
        APIs.
    -   The reversal date and webhook entry date are calculated in UTC.
        As a result, between midnight and 05:30 IST, the UTC date is
        still the previous calendar day.
-   Idempotency keys: A key can be up to 100 characters long. 
-   IDs: Journal-entry IDs use numeric `BIGINT AUTO_INCREMENT`
    values. For this exercise, that is sufficient; tenant security does
    not depend on IDs being difficult to guess.
-   JSON response: The request format follows the brief. Responses
    also include `id` and `postedAt`, and reversal responses include
    `reversesEntryId`. Monetary values are always returned as strings

------------------------------------------------------------------------

4. Improvements I would make with more time

There are a few areas I would strengthen before using this service in a production environment.

-   Strengthen the webhook retry job for production.
    -   Set a maximum number of retry attempts and raise an alert when
        an event reaches that limit.
    -   Use `SELECT ... FOR UPDATE SKIP LOCKED` so that two application
        instances do not work on the same event at the same time. The
        idempotency key already prevents duplicate entries, but avoiding
        duplicate work would be more efficient.
		
-   Use a verified JWT claim for the tenant ID instead of trusting the `X-Tenant-Id` header.
-   As the size of the ledger increases over time i would used a in memory data retrival.

Current limitations to be aware of

The main weakness is tenant isolation. It works automatically for normal
JPQL queries, but native SQL and primary-key lookups such as
`entityManager.find` can bypass the Hibernate tenant filter. At the
moment, the tenant test and code review are the safeguards against
someone introducing one of those paths.

At around 100 times the current traffic, I expect the balance endpoint
to become a bottleneck first. It calculates the balance by summing an
account's journal lines on every request. The index helps, but the
amount of work grows as the ledger history grows. After that, the single
MySQL server would become a shared bottleneck for writes, unique-key
checks and webhook retries.

------------------------------------------------------------------------

5. Features I intentionally left out

I kept the implementation focused on the requirements in the brief.

-   Kafka is not implemented. This part is optional
    in the brief, which says a clear written explanation is acceptable.
    I focused my implementation time on the required behaviour and have
    described the transaction outbox approach below.
-   No Docker setup. The brief accepts a documented run command.
    Using a local MySQL server was quicker to set up and debug for this
    exercise.

How I would implement the optional outbox

The main problem to avoid is publishing a Kafka message inside a
database transaction. If the message is published but the database
transaction later rolls back, downstream systems may receive an event
for a journal entry that was never saved.

A transactional outbox avoids that mismatch:

1.  In the same database transaction that saves the journal entry,
    insert a record into an `outbox_events` table. The record contains
    the entry ID, tenant ID, event payload and a `published_at` value
    set to `NULL`. If the transaction rolls back, both the journal entry
    and outbox record are rolled back. If it commits, both are saved.
2.  A separate publisher reads unpublished records. The publisher
    sends each event to Kafka and updates `published_at` only after
    Kafka confirms receipt.
3.  Delivery is **at least once**. For example, if the publisher crashes
    after sending the event but before updating `published_at`, it will
    send that event again after restarting. Consumers therefore need to
    deduplicate messages by journal-entry ID, much like the webhook
    handler deduplicates using `event_id`.

This is similar to the inbox pattern already used for payment webhooks:
save the event in our own database first, then process it in a way that
can safely be retried.
