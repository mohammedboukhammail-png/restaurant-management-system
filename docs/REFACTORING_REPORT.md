# Refactoring report: Restaurant Management System

## 1. Starting point

The project is a Spring Boot 3.2 / Java 17 restaurant management application (menu, orders, kitchen display, inventory, reservations, billing, reports). It already had a layered structure, a REST API documented with Swagger, and some unit tests.

The goal of this work was to improve the internal quality of the code **without changing what the application does**, and to add the engineering practices that were missing (containerisation, CI/CD, UML documentation).

## 2. Approach

I followed the same loop for every change:

1. **Find a code smell**: read the largest and most central classes first (`OrderServiceImpl` was the biggest service, at 349 lines).
2. **Make sure tests protect the behaviour**: existing tests (`OrderServiceTest`) were kept green, and new tests were written for the code being extracted, before or together with the extraction.
3. **Apply one refactoring**: one smell, one commit, with a message that explains *why*.
4. **Check that the code still compiles and the tests still pass**, then move on.

Small atomic commits make each step easy to review, and easy to revert if one of them is wrong. `git log --oneline` shows the sequence.

### First finding: the code did not compile

Before any design work, the analysis showed that commit `b5b20c3` ("Fix critical bugs...") had **cut off the end of 165 Java files**, as well as `pom.xml` and several resources, and had padded other files with NUL bytes. For example, `OrderStatus.java` stopped in the middle of a comment, so the enum was never closed.

The first commit restores the missing endings from the last complete version (`f570ff7`) **while keeping the real bug fixes** made in `b5b20c3` (for example the corrected form actions in `orders/detail.html` and the new `ReservationService.findByCustomer`). A script compared each file with its previous version: when the old file simply continued the new one, the tail was restored; when both versions had real changes, the new content was kept and only the missing tail was appended.

## 3. Code smells found and refactorings applied

| # | Code smell | Where | Refactoring | Result |
|---|---|---|---|---|
| 1 | **Broken / truncated files** | 165 Java files, `pom.xml` | Restore missing tails, strip NUL bytes | The project builds again |
| 2 | **Switch statement / feature envy**: the order state machine was a `switch` inside the service, plus helpers `isAfterConfirmed()` and an unused `ACTIVE_STATUSES` constant | `OrderServiceImpl` | *Move method* into `OrderStatus` (`allowedNextStatuses`, `canTransitionTo`, `isTerminal`, `isEditable`, `isAcceptedByKitchen`) | The rules live with the data they describe and are tested without Spring |
| 3 | **Duplicated code**: two almost identical loops to deduct and restore stock; the order service depended on two inventory repositories | `OrderServiceImpl.deductInventory / restoreInventoryForItem` | *Extract class* `IngredientStockManager` (`consume`, `release`) | One implementation; stock is checked for **all** ingredients before any change |
| 4 | **Magic number, duplicated in two places**: `TAX_RATE = 0.10` in the service and `divide(1.10)` in `OrderResponse` | service + DTO | *Replace with Strategy*: `TaxPolicy`, `PercentageTaxPolicy`, `OrderTotalCalculator` | One source of truth; a new tax rule needs no change in callers |
| 5 | **Long method + duplicated code**: `createOrder` was 60 lines with numbered "step" comments; the 20 lines creating an `OrderItem` were copied in `addItemToOrder` | `OrderServiceImpl` | *Extract method*: `addLine`, `findAvailableMenuItem`, `findUsableTable`, `changeTableStatus`, `changeStatus` | Methods read like the business process; a `null` availability flag no longer causes a `NullPointerException` |
| 6 | **Duplicated code**: the same offset/subList/`PageImpl` arithmetic in three methods | `OrderServiceImpl`, `ReservationServiceImpl` (×2) | *Extract utility* `PageUtils.paginate` | One tested implementation, handles unpaged requests and pages past the end |
| 7 | **Long lambda chain**: five inline filters in `findAll` | `OrderServiceImpl` | *Introduce parameter object* `OrderSearchCriteria` (a record implementing `Predicate<Order>`) | Each filter has a name and is unit-tested; a missing `createdAt` no longer crashes the date filter |
| 8 | **Secret in source code**: the real MySQL password was the default value in `application.properties` | configuration | *Externalise configuration*: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SPRING_PROFILES_ACTIVE` | No credentials in git; the same jar runs locally, in Docker and in CI |

After these changes `OrderServiceImpl` went from 349 to 293 lines. More importantly, it now only coordinates the order workflow, and the business rules it used to contain are in small classes that can be tested on their own.

## 4. How each best practice was applied

### SOLID principles

- **Single Responsibility**: `OrderServiceImpl` used to manage the state machine, stock, tax, filtering and pagination. Each of these is now its own class (`OrderStatus`, `IngredientStockManager`, `OrderTotalCalculator`, `OrderSearchCriteria`, `PageUtils`).
- **Open/Closed**: a new tax rule (for example tax-free takeaway) is a new `TaxPolicy` implementation; `OrderTotalCalculator` and the order service do not change. `OrderTotalCalculatorTest` shows this with a zero-rate policy.
- **Liskov Substitution**: any `TaxPolicy` can replace `PercentageTaxPolicy` because the calculator only uses the interface contract (`taxOn`, `subtotalOf`).
- **Interface Segregation**: `TaxPolicy` has only the two methods its clients need. The existing service interfaces (`OrderService`, `ReservationService`, ...) were kept small and role-specific.
- **Dependency Inversion**: the order service receives its collaborators through the constructor (Spring injection), and the calculator depends on the `TaxPolicy` abstraction, wired in `PricingConfig`. This is also what makes the classes easy to test with mocks or simple fakes.

### Design patterns

| Pattern | Where | Why it fits |
|---|---|---|
| **State** (enum-based) | `OrderStatus` | Each state knows its legal next states; adding a state means editing one place |
| **Strategy** | `TaxPolicy` / `PercentageTaxPolicy` used by `OrderTotalCalculator` | Tax rules change independently of order handling |
| **Specification** (as a `Predicate`) | `OrderSearchCriteria` | Combines optional filters in a named, testable object |
| **Builder** (existing, via Lombok) | entities and DTOs | Readable construction of objects with many fields |
| **Repository** (existing) | Spring Data JPA repositories | Separates persistence from business logic |
| **DTO** (existing) | `dto/request`, `dto/response` | JPA entities are never exposed by the API |

Patterns were only used where they solve a real problem in this code. For example, no Factory was added because object creation was not a problem here.

### Test-Driven Development

Each extracted class comes with its own unit test, committed in the same step as the class. The tests describe the expected behaviour (red), the code is moved and adjusted until they pass (green), and then it is cleaned up (refactor). Because they need no Spring context or database, they run in milliseconds.

New test classes: `OrderStatusTest` (parameterised tests for every transition), `IngredientStockManagerTest`, `OrderTotalCalculatorTest`, `OrderSearchCriteriaTest`, `PageUtilsTest`. `OrderServiceTest` was updated to build the service with its real collaborators over mocked repositories, and new cases cover unavailable items, editing an order that is already being prepared, freeing the table on completion, and cancelling a pending order. JaCoCo produces the coverage report (`target/site/jacoco/index.html`).

### Containerisation

- `Dockerfile`: a multi-stage build. Maven builds the jar in the first stage (with dependencies cached in their own layer), and the second stage runs it on a small JRE image as a **non-root** user.
- `docker-compose.yml`: starts MySQL 8 and the application together. The app waits for the database health check, and the password comes from an environment variable or a git-ignored `.env` file.

### API

The application already exposed a versioned REST API (`/api/v1/...`) with OpenAPI documentation (Swagger UI at `/swagger-ui.html`) and a Postman collection. The refactoring kept every endpoint and its contract unchanged; the controllers did not need to change because the service interfaces stayed the same.

### CI/CD

`.github/workflows/ci.yml` runs on every push and pull request. It sets up JDK 17, starts a MySQL service container, runs `mvn -B package` (compile + all tests), and uploads the test and coverage reports as artifacts. A second job builds the Docker image, so a broken `Dockerfile` is detected immediately.

### Clean code

- **Clear naming**: `consume` / `release` instead of `deductInventory` / `restoreInventoryForItem`; `isAcceptedByKitchen` instead of `isAfterConfirmed`.
- **Small focused functions**: `createOrder` reads as a short sequence of named steps instead of numbered comments.
- **No duplication**: order-line creation, stock updates, pagination and the tax rule each exist once.
- **No dead code**: the unused `ACTIVE_STATUSES` constant and unused imports were removed.

### UML

`docs/UML.md` contains Mermaid diagrams that GitHub renders: the layered architecture, the domain model, `OrderServiceImpl` before and after the refactoring, the order state diagram (generated from the same rules as `OrderStatus`), the create-order sequence diagram, and the Docker/CI deployment view.

## 5. Limitations and next steps

- **Filtering and pagination still happen in memory** (`findAll` loads all orders). This keeps the original behaviour, but the clean next step is to turn `OrderSearchCriteria` into a JPA `Specification` so the database does the filtering.
- **Side effects inside the service**: WebSocket notifications and audit logging are called directly from `OrderServiceImpl`. Publishing domain events (Observer pattern, using Spring `ApplicationEventPublisher`) would decouple them further.
- `RmsApplicationTests` needs a running MySQL instance because it uses the `dev` profile; moving it to the H2 `test` profile would make the full-context test faster.
