# Farm Tracker — Testing Plan

**Names:** Kaze Ralph Bertrand

**id:** 27410

**Course:** Software Testing Techniques

**System:** Farm Tracker

**Architecture:** React 18 and TypeScript frontend, Spring Boot 3.4 REST API using Java 21, and PostgreSQL 15 or later.

## 1. Purpose

This document explains how Farm Tracker should be tested to check that it works correctly, that user data stays separate, and that major errors are handled clearly.

The plan follows the features currently implemented:

- Account registration and login using a username or email address.
- Password hashing and JWT bearer authentication.
- Field, crop, livestock, expense, and harvest operations.
- One harvest record for each crop.
- Planting and harvest date validation.
- Field, crop, expense, livestock, and dashboard views.
- PostgreSQL persistence through Spring Data JPA.

## 2. Testing Objectives

Testing should demonstrate that:

1. Users can register, log in, and sign out.
2. Fields, crops, expenses, harvests, and livestock can be added, viewed, changed, and removed when allowed.
3. One user cannot view or change another user's records.
4. Invalid values are rejected by the application.
5. Dashboard numbers match the stored records.
6. The frontend communicates correctly with the backend.
7. The system remains understandable and usable on normal laptop and mobile-sized screens.
8. Important errors are shown without displaying passwords, tokens, SQL, or technical stack traces.

## 3. Scope

### 3.1 In Scope

#### Backend

- Registration and login.
- Username and email uniqueness.
- Password hashing and JWT authentication.
- Protected API endpoints.
- Field, crop, livestock, expense, and harvest CRUD operations.
- Field and livestock relationships.
- Crop status changes to `HARVESTED`.
- One-harvest-per-crop rules.
- Date, number, and required-field validation.
- Dashboard totals and crop summaries.
- Per-user record ownership.
- PostgreSQL persistence.
- CORS and basic API error responses.

#### Frontend

- Registration and login screens.
- Session sign-out behavior.
- Dashboard and empty states.
- Fields, crops, harvests, expenses, and livestock pages.
- Create and edit dialogs.
- Search fields and delete confirmations.
- Loading, success, and error messages.
- Desktop and small-screen layouts.

#### Integration

- React calls to the Spring Boot API.
- Spring Boot calls to PostgreSQL.
- Complete workflows with at least two accounts.
- Basic usability and basic security checks.
- Manual API testing and existing Maven tests.

### 3.2 Out of Scope

- Native mobile applications.
- Offline synchronization and mobile data storage.
- Teams, farm sharing, invitations, or administrator accounts.
- Accounting, tax, bank, weather, mapping, email, or payment services.
- Export to PDF or spreadsheet files.
- Multiple harvest records for one crop.
- Advanced penetration testing.
- Automated database migration tooling.
- Large-scale load, stress, or multi-server testing.
- Complex browser automation requiring advanced setup.

## 4. System Under Test

### 4.1 Backend

- `AuthController` and `AuthService`.
- `FarmDataController` and `FarmDataService`.
- JWT authentication filter and Spring Security configuration.
- JPA entities and repositories.
- Request validation and HTTP exception responses.

### 4.2 Frontend

- `App.tsx` views and workflows.
- `api.ts` request and session handling.
- Authentication, dashboard, and record dialogs.
- Browser local storage used for the token and account information.

### 4.3 Supporting Environment

- Java 21.
- Maven.
- Node.js 20 or later and npm.
- PostgreSQL 15 or later.
- Vite development server.
- Separate test PostgreSQL database.

## 5. Test Strategy

### 5.1 Testing Types

The following types will be used:

1. **Unit testing** checks individual methods and calculations.
2. **API/component testing** checks controllers, validation, HTTP status codes, and JWT protection.
3. **Database/integration testing** checks that data is saved and retrieved correctly with PostgreSQL.
4. **End-to-end testing** checks complete journeys through the React frontend and API.
5. **Manual exploratory testing** checks layouts, navigation, and unusual user actions.
6. **Basic security testing** checks login protection and whether one account can access another account's data.
7. **Basic usability testing** checks labels, errors, keyboard use, and mobile/laptop layouts.

### 5.2 Test Approach

Testing will use both automated and manual methods:

- Run the existing Maven tests after backend changes.
- Add simple JUnit tests for important business rules.
- Test API endpoints using the browser developer tools or a tool such as Postman.
- Use one or two test accounts and a separate test database.
- Record all test results in the test case table in Section 6.
- Re-run relevant tests after a fix.
- Perform a small end-to-end test before each project submission.

### 5.3 Test Levels

#### Static and build checks

- `mvn -f backend/pom.xml test`
- `cd frontend && npm run build`
- Review TypeScript, Maven, and Java errors.
- Confirm all required environment variables are set for local testing.

Pass when both builds complete successfully and no new compile errors are reported.

#### Unit testing

Unit tests will focus on:

- Rejecting a harvest date before planting.
- Rejecting an expected harvest date before planting.
- Rejecting a second harvest for one crop.
- Changing a crop status to `HARVESTED` after its harvest is recorded.
- Calculating active crops, harvested crops, field counts, and expense totals.
- Hiding JPA relationships and exposing field IDs in JSON.
- Checking blank names and positive field, harvest, and expense values.

The existing JUnit tests are useful examples but do not cover the whole system.

#### API and component testing

Each protected API endpoint will be tested with:

- No token.
- A valid token.
- A missing or incorrectly formatted field.
- A value from another account.
- A valid and invalid record ID.
- A valid and invalid enum value where applicable.

API testing will confirm the response status, body, and database result.

#### Database integration testing

Integration tests should use an isolated PostgreSQL database and test:

- Registration stores a BCrypt password hash, not plaintext.
- Data remains available after it is read and reopened in the application.
- Crops and livestock are connected to the correct field.
- Expenses and harvests are connected to the correct crop.
- Field deletion is blocked while crops remain.
- Deleting a crop removes that crop's harvest and expenses.
- Two accounts cannot see each other's records.

#### End-to-end testing

Manual browser testing will cover:

- Register, log in, and sign out.
- Add, edit, and delete a field.
- Add, edit, and delete a crop.
- Add a harvest and an expense.
- Add, edit, and delete a livestock record.
- View the dashboard and confirm displayed totals.
- Search and filter each relevant page.

#### Usability testing

Usability checks include:

- Buttons and labels are easy to understand.
- Required fields are clearly identified.
- Validation and server errors are readable.
- Delete actions require confirmation.
- The main features work by keyboard.
- Desktop and small-screen layouts do not hide essential actions.

#### Basic security testing

- Protected endpoints reject requests without a valid bearer token.
- Passwords are never displayed or returned by the API.
- One account cannot read or update another account's field, crop, expense, harvest, or livestock data.
- Invalid JWTs do not grant access.
- CORS only allows the configured frontend origin.
- Error responses do not expose SQL or internal stack traces.

## 6. Test Cases

The following test cases should be executed and marked `PASS` or `FAIL` in the Result column.

| TC ID | Area | Precondition | Test Steps | Expected Result | Pass/Fail Criteria | Result |
|---|---|---|---|---|---|---|
| TC-AUTH-001 | Registration | Test database is available | Submit a unique username, valid email, and password | Account is created and a JWT response is returned | Status `200`; account exists; password is hashed |  |
| TC-AUTH-002 | Registration | Existing account is known | Register with the same username or email | Registration is rejected | Status `409`; no duplicate account is created |  |
| TC-AUTH-003 | Registration | Login page is open | Submit an invalid email or a password shorter than 8 characters | Registration is rejected | Status `400`; no account is created; validation message is clear |  |
| TC-AUTH-004 | Login | Existing account is known | Log in using the username and correct password | Login succeeds | Valid JWT and account details are returned |  |
| TC-AUTH-005 | Login | Existing account is known | Log in using the email and correct password | Login succeeds | Valid JWT and account details are returned |  |
| TC-AUTH-006 | Login | Existing account is known | Enter a wrong password or unknown identifier | Login fails | Status `401` or `404`; no token is returned |  |
| TC-AUTH-007 | Session | Valid session is active | Sign out and try to open protected data | Protected data is unavailable | Token is removed; protected API request returns `401` |  |
| TC-AUTH-008 | JWT | Protected endpoint is selected | Call the endpoint without a bearer token | Request is rejected | Status `401` or redirect-like security rejection; no data is returned |  |
| TC-FIELD-001 | Field create | User is logged in | Add a field with name and size greater than zero | Field is saved and shown | Field appears once with the submitted values |  |
| TC-FIELD-002 | Field validation | User is logged in | Submit an empty name or zero/negative size | Field is rejected | Status `400`; no field is created |  |
| TC-FIELD-003 | Field update | Existing field is available | Change name, location, size, or soil type | Field is updated | Reloaded field contains all changed values |  |
| TC-FIELD-004 | Field delete | Field has no crops or livestock | Delete the field and confirm | Field is removed | Field is absent after reload |  |
| TC-FIELD-005 | Field delete | Field contains crops | Try to delete the field | Field is not deleted | Status `409`; clear crop-removal message |  |
| TC-CROP-001 | Crop create | A field exists | Add a crop with planting and expected harvest dates | Crop is saved under the selected field | Crop appears in the selected field and crop list |  |
| TC-CROP-002 | Crop validation | A field exists | Set the expected harvest before the planting date | Crop is rejected | Status `400`; clear date message; no crop is created |  |
| TC-CROP-003 | Crop update | Existing crop is available | Change crop details or status | Crop is updated | Reloaded crop shows the changed values |  |
| TC-CROP-004 | Crop delete | Existing crop is available | Delete the crop | Crop and related harvest/expenses are removed | Crop is absent; no old harvest or expense is shown |  |
| TC-HRV-001 | Harvest create | Crop exists and has no harvest | Enter a harvest date and positive yield | Harvest is saved and crop becomes `HARVESTED` | Status success; harvest values persist; status is `HARVESTED` |  |
| TC-HRV-002 | Harvest validation | Existing crop has a planting date | Enter a harvest date before planting | Harvest is rejected | Status `400`; no harvest row is created |  |
| TC-HRV-003 | Harvest validation | Crop exists | Enter zero or negative yield | Harvest is rejected | Status `400`; no harvest row is created |  |
| TC-HRV-004 | Harvest uniqueness | Crop already has a harvest | Try to record another harvest | Second harvest is rejected | Status `409`; only one harvest remains |  |
| TC-EXP-001 | Expense create | Existing crop is available | Add an expense using each supported category | Expense is saved | Expense appears in ledger and crop totals |  |
| TC-EXP-002 | Expense validation | Existing crop is available | Enter zero, negative, or missing amount | Expense is rejected | Status `400`; no invalid expense is stored |  |
| TC-EXP-003 | Expense total | Crop has multiple expenses | Open dashboard and expense ledger | Totals match stored amounts | Ledger and dashboard show the same correct sum |  |
| TC-LIV-001 | Livestock create | A field exists | Add an animal type, count, field, and optional details | Livestock is saved | Record appears under the selected field |  |
| TC-LIV-002 | Livestock validation | A field exists | Enter an empty type or negative count | Livestock is rejected | Status `400`; no record is created |  |
| TC-LIV-003 | Livestock update | Existing livestock is available | Change count, field, type, or health status | Livestock is updated | Reloaded record shows changed values |  |
| TC-LIV-004 | Livestock delete | Existing livestock is available | Delete and confirm the livestock record | Record is removed | Record is absent after reload |  |
| TC-DASH-001 | Dashboard empty | Account has no fields or crops | Open dashboard | Empty state is shown | Field count is zero and first-run guidance is visible |  |
| TC-DASH-002 | Dashboard totals | Account has known fields, crops, and expenses | Open dashboard | Counts and totals match test data | Field, active crop, harvested crop, yield, and expense values are correct |  |
| TC-ISO-001 | Data isolation | Two accounts have separate records | Use Account B to view and search | Account B sees only its own data | Account A records are absent |  |
| TC-ISO-002 | Data isolation | Account A IDs are known | Use Account B to update or delete Account A IDs | Cross-account change is rejected | Status `404`; Account A data remains unchanged |  |
| TC-UI-001 | Layout | App is open in desktop browser | Navigate every page and resize to a small screen | Main features remain usable | No overlapping text or inaccessible primary controls |  |
| TC-UI-002 | Errors | Backend returns a validation error | Submit invalid data | Frontend shows a clear message | Error is visible near the action and technical details are hidden |  |
| TC-UI-003 | Delete confirmation | A field, crop, or livestock record exists | Click delete and choose cancel | Record is retained | No API delete request occurs and record remains |  |
| TC-BLD-001 | Build | Source code and dependencies are available | Run Maven test and frontend build | Project builds successfully | No compile or test failure; build commands exit with success |  |

## 7. Traceability Matrix

| Requirement | Test Cases |
|---|---|
| Account registration and unique details | TC-AUTH-001, TC-AUTH-002, TC-AUTH-003 |
| Login using username or email | TC-AUTH-004, TC-AUTH-005, TC-AUTH-006 |
| Sign-out and protected endpoints | TC-AUTH-007, TC-AUTH-008 |
| Field creation, update, and deletion | TC-FIELD-001 through TC-FIELD-005 |
| Crop creation and date rules | TC-CROP-001, TC-CROP-002, TC-CROP-003 |
| Crop deletion | TC-CROP-004 |
| Harvest validation and uniqueness | TC-HRV-001 through TC-HRV-004 |
| Expense storage and totals | TC-EXP-001 through TC-EXP-003 |
| Livestock CRUD operations | TC-LIV-001 through TC-LIV-004 |
| Dashboard totals and empty state | TC-DASH-001, TC-DASH-002 |
| Per-user data isolation | TC-ISO-001, TC-ISO-002 |
| Frontend usability and validation | TC-UI-001, TC-UI-002, TC-UI-003 |
| Project builds and existing tests | TC-BLD-001 |

## 8. Test Data and Environment

### 8.1 Local Test Environment

Use one dedicated PostgreSQL test database and do not use personal or real farm data.

- Backend: `http://localhost:8080`
- Frontend: `http://localhost:5173`
- Database: `farm_tracker_test`
- Java: 21
- Node.js: 20 or later
- PostgreSQL: 15 or later

The test database may be reset before a test cycle. Example test accounts are:

- `tester-a`: account used for the complete farm workflow.
- `tester-b`: account used for data-isolation checks.
- `invalid-user`: account used only for invalid registration and login data.

Use simple, non-sensitive passwords for test accounts.

### 8.2 Representative Values

- Field names: `North Field`, `Greenhouse 1`.
- Field sizes: `0.01`, `2.50`, `0`, `-1`.
- Crop names: `Maize`, `Beans`.
- Crop statuses: `PLANTED`, `GROWING`, `HARVESTED`.
- Crop dates: valid future and past dates, equal planting/harvest dates, and reversed dates.
- Yield units: `KG`, `TONS`, `BAGS`.
- Yield quantities: `0.01`, `125.50`, `0`, `-10`.
- Expense categories: `SEEDS`, `FERTILIZER`, `LABOR`, `EQUIPMENT`.
- Expense amounts: `10.00`, `125.75`, `0`, `-5`.
- Livestock counts: `0`, `1`, `25`, `-1`.

Before a test, record the expected data so dashboard totals and expense totals can be checked against it.

## 9. Defect Reporting

For every failed test, record:

- Test case ID.
- Date and tester name.
- Account used.
- Browser or API tool used.
- Steps taken.
- Expected result.
- Actual result.
- Status code or UI error where available.
- Screenshot or short text evidence.
- Database result after the failure.
- Severity and whether it can be repeated.

### 9.1 Defect Severity

- **Critical:** another account can access or change data, authentication is bypassed, or stored values are corrupted.
- **High:** a main workflow such as login, field, crop, expense, harvest, or livestock operation does not work.
- **Medium:** validation or totals are incorrect, but there is a limited workaround.
- **Low:** a small layout, wording, or cosmetic issue with no effect on core behavior.

Critical and High defects must be fixed before the project is accepted.

## 10. Entry Criteria

Testing can begin when:

- Java 21 and Node.js 20 or later are installed.
- PostgreSQL is running and the test database is available.
- Backend and frontend environment settings are configured.
- Existing Maven tests run.
- Test accounts and representative data are prepared.
- This test plan and the requirements are available to the tester.

## 11. Exit and Item Pass/Fail Criteria

A test case passes only if every item in its Pass/Fail Criteria column is satisfied.

The project testing is complete when:

- Every Critical and High-priority test case passes.
- At least 95% of all listed test cases pass.
- No open Critical or High defect remains.
- Registration, login, sign-out, and protected endpoint checks pass.
- Two-account data-isolation tests pass.
- Field, crop, harvest, expense, livestock, and dashboard workflows pass.
- The Maven tests and frontend build complete successfully.
- Desktop and small-screen checks show no inaccessible core controls.
- Known Low and Medium issues are listed and understood.

A test case must be marked `FAIL` if an expected status, value, message, database change, UI result, or security result is not achieved.

## 12. Regression Testing

After a code change, at least the following should be repeated:

- TC-BLD-001.
- TC-AUTH-004 or TC-AUTH-005.
- TC-AUTH-008 and one data-isolation case.
- A field, crop, harvest, expense, or livestock case affected by the change.
- TC-DASH-002 if dashboard or totals code changed.

Before final project submission:

1. Reset the test database.
2. Run all existing Maven tests.
3. Build the frontend.
4. Execute the complete test case table.
5. Review and report all failures.

## 13. Roles and Responsibilities

- **Developer:** fixes defects, runs builds, and adds or updates JUnit tests.
- **Tester:** executes test cases, records Pass/Fail results, and reports defects.
- **Project owner or instructor:** confirms requirements and approves completed work.
- **Database tester:** prepares and resets the PostgreSQL test database.

For a small team or individual project, one person may perform several roles.

## 14. Test Deliverables

The testing cycle should produce:

- This completed testing plan.
- A copy of the test case table with each Result marked `PASS` or `FAIL`.
- Maven test output.
- Frontend build output.
- Screenshots or short notes for important end-to-end checks.
- A defect list with severity and status.
- A short summary stating whether the testing exit criteria were met.
