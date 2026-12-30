# Implementation defect report

Scope: defects reproduced in this task-management API at baseline commit `bf9166de78445c2508daa18ec78bb5ebebd9f2ea`, then fixed and covered by regression tests. These are not claims about an external assessment portal.

Use synthetic data only. For the PATCH cases, first create a task with `POST /api/tasks`, body `{"title":"Validate JSON types"}`, and use its returned UUID. A new task has status `TODO` and version `0`.

## DEF-001: Non-string text fields are accepted through conversion

Severity: Medium. Status: Fixed.

Reproduction:

1. Send `POST /api/tasks` with `Content-Type: application/json`.
2. Use body `{"title":123}`.

Expected: HTTP 400 because the title must be a JSON string; no task is created.

Baseline actual: HTTP 201 with numeric input converted to text. Boolean titles and numeric descriptions were also accepted.

Fix: Explicitly reject integer, float, and boolean input for textual JSON fields.

Regression: `TaskApiIntegrationTests.rejectsNonStringTextFields`. It also verifies that rejected requests do not create tasks.

## DEF-002: Status accepts an enum ordinal instead of a status name

Severity: Medium. Status: Fixed.

Reproduction:

1. Create a task.
2. Send `PATCH /api/tasks/{id}/status` with body `{"status":0,"version":0}`.

Expected: HTTP 400 because status must be `TODO`, `IN_PROGRESS`, or `DONE` as a JSON string.

Baseline actual: HTTP 200; `0` was interpreted as the first enum value, `TODO`.

Fix: Enable rejection of numeric enum values.

Regression: `TaskApiIntegrationTests.rejectsCoercedStatusOrVersion`.

## DEF-003: Non-integer version input is silently converted

Severity: Medium. Status: Fixed.

Reproduction:

1. Create a task with version 0.
2. Send `PATCH /api/tasks/{id}/status` with body `{"status":"IN_PROGRESS","version":0.9}`.
3. In a separate fresh task, repeat with `"version":"0"`.

Expected: HTTP 400 because version is a nonnegative JSON integer. The task remains unchanged.

Baseline actual: HTTP 200. The fractional number was truncated and the string was converted to an integer, allowing an unintended update.

Fix: Disable fractional-to-integer and scalar coercion.

Regression: `TaskApiIntegrationTests.rejectsCoercedStatusOrVersion`. It verifies status and version remain unchanged after rejection.

## DEF-004: Method errors do not follow the documented error format

Severity: Low. Status: Fixed.

Reproduction:

1. Send `PUT /api/tasks` with `Content-Type: application/json` and body `{}`.
2. Inspect the status, response content type, and body.

Expected: HTTP 405 with an Allow header and a Problem Details JSON response, consistent with the documented error format.

Baseline actual: The HTTP status was 405, but the MockMvc response had no content type or Problem Details body.

Fix: Enable Spring MVC Problem Details for framework exceptions. Give the application-specific advice explicit priority so field-validation responses retain their `errors` object.

Regression: `TaskApiIntegrationTests.methodAndMediaTypeErrorsUseProblemDetails` checks 405 and 415 responses. Existing blank-title tests verify field-level errors remain available.

## Additional reliability checks

- `TaskPersistenceTests.twoTransactionsCannotOverwriteTheSameVersion` reads one row through two independent persistence contexts, commits the first update, and verifies the stale second update fails without overwriting the first.
- `FileDatabasePersistenceTests.retainsTaskAndAllowsWritesAfterContextRestart` closes and reopens the application against one file-backed database, then checks saved state and subsequent update/delete operations.
- Boundary tests accept a 200-character title and 2,000-character description; existing tests reject values one character beyond each limit.
- Repeating the current status preserves the task version.
