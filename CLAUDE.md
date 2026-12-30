# CLAUDE.md — novasys_school_backend

Team notes for AI coding assistants working on this Spring Boot repo. Committed
to the shared branch. Per-person preferences live in `CLAUDE.local.md`, which
is ignored. If anything here disagrees with the code, trust the code and tell
the author.

## 1. Hard rules

- Never run a git command that writes: `commit`, `push`, `pull`, `merge`,
  `rebase`, `reset`, `checkout` of a branch, force push, `stash`. Read-only
  git is fine: `status`, `log`, `diff`, `branch`, `blame`, `fetch`,
  `rev-parse`.
- Never work on `main` or `dev` directly. Changes go on a feature branch and
  into a pull request.
- Never add a `Co-Authored-By:` line or any "Generated with ..." / "🤖" line
  to a commit message, PR description, file header or doc. Commit messages
  must look like a human wrote them.
- Never change a file in another member's module without asking its owner
  first (see section 2).
- Never claim something works unless it was actually built or tested. Report
  failures and anything that could not be run.
- Never hardcode a password, API key or other credential. Use environment
  variables or an untracked `application-local.properties`.
- Never delete rows from the database as part of a code change. "Delete" is
  a soft delete on every entity that supports it (see section 6).

## 2. Who owns what

Each module has one owner. Ask them before changing a file in their folder.

- **Payment — Yasiru.** `com.novasys.school.payment` and, in the Thymeleaf
  admin, `AdminPaymentsController.java` + `templates/admin/payments.html`.
- **Complaints / Support — Yasiru.** `com.novasys.school.support` and, in the
  Thymeleaf admin, `AdminSupportController.java`, `AdminSupportBadgeAdvice.java`,
  `templates/admin/support.html`, `templates/admin/support-ticket.html`,
  `static/css/admin-support.css`.
- **Driver — Samani.** `com.novasys.school.driver` (profile setup, vehicle,
  verification, documents, pricing, driver bank fields).
- **Tracking — Chamika.** `com.novasys.school.tracking` (routes, route stops,
  geofences, GPS, bus-location history, `HaversineUtil`).
- **Auth — Vishmi.** `com.novasys.school.auth` (sign-up, sign-in, Google,
  password reset, JWT) and `com.novasys.school.parent` (parent profile and
  student management).
- **Admin — Kavindu.** `com.novasys.school.controller.web.admin`
  (dashboard, overview, students, driver verification, reports, admin
  sign-in). All admin pages are Thymeleaf + form login, not a JSON API.
- **Shared, nobody edits alone** — see section 3.

Admin templates under `templates/admin/` are Kavindu's except
`admin/payments.*` and `admin/support*.*`, which are Yasiru's.

## 3. Shared files — ask first

- `pom.xml`.
- `src/main/resources/application.properties` and
  `src/test/resources/application.properties`.
- Everything under `src/main/java/com/novasys/school/config/`:
  `AdminSecurityConfig`, `ParentApiSecurityConfig`,
  `DriverApiSecurityConfig`, `SecurityConfig`, `ApiCorsConfig`,
  `WebSocketConfig`, `GoogleAuthConfig`, `UploadsWebConfig`,
  `AdminAccountInitializer`, `AdminUserDetailsService`.
- The shared entities in `com.novasys.school.entity`: `User`, `Student`,
  `Driver`, `Vehicle`, `Trip`, `TripStudent`, and the enums beside them.
- Everything in `com.novasys.school.repository`.
- Everything under `src/main/resources/templates/fragments/` (shared admin
  layout and sidebar).
- `dev-seed.sql`.
- `NovasysSchoolBackendApplication.java`.

## 4. Architecture

- **Layers: Controller → Service → Repository.** Controllers are thin and
  translate HTTP; services hold the business logic and own the transaction;
  repositories are Spring Data JPA.
- **Constructor injection only.** No `@Autowired` on fields.
- **Response envelope.** Every REST reply uses
  `com.novasys.school.tracking.dto.ApiResponse<T>` —
  `{ success, message, data, timestamp }`. Use `ApiResponse.ok(data)` and
  `ApiResponse.error(message)`. The Flutter apps all read this shape.
- **One exception handler per module.**
  `@RestControllerAdvice(basePackages = "com.novasys.school.<module>")`, so
  other modules' errors are never caught here. Translate the module's own
  exceptions into `ApiResponse.error(...)` with the right HTTP status.
- **Services.** `@Transactional` by default, `@Transactional(readOnly = true)`
  for read-only queries.
- **Entities.** Lombok
  `@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder`.
- **Validate every incoming request.** Jakarta Bean Validation (`@Valid`,
  `@NotBlank`, `@Size`, `@Min`, `@Pattern`, etc.) on every DTO field; return
  a clear message for every failure.
- **Money is `BigDecimal`** in Java and `DECIMAL(12,2)` in the database.
  Currency is **LKR**. Round with `RoundingMode.HALF_UP`.

## 5. Security

Four `SecurityFilterChain` beans in `config/`, in this order:

1. `AdminSecurityConfig` (`@Order(1)`) — `/admin/**`, form login, normal
   session, **CSRF stays on**. Every admin form posts a `_csrf` token.
2. `ParentApiSecurityConfig` (`@Order(2)`) — `/api/parent/**`, requires
   `hasRole("PARENT")`, JWT, stateless, no CSRF.
3. `DriverApiSecurityConfig` (`@Order(3)`) — `/api/driver/**`, requires
   `hasRole("DRIVER")`, JWT, stateless, no CSRF.
4. `SecurityConfig` — the open fallback for everything else.

**There is no `/api/admin/**` chain and there must not be one.** An admin
JSON path would fall through to the open chain and be readable by anybody.
Everything the admin does goes through signed-in `/admin/...` Thymeleaf
pages.

Per-request rules:

- **The caller's id comes from the JWT, never from the request body.**
  Controllers read `@AuthenticationPrincipal AuthenticatedUser caller` then
  `caller.id()`. `AuthenticatedUser` is a record
  `(Long id, String email, Role role)` in `com.novasys.school.auth.security`.
- **Someone else's row is 404, not 403.** Reading or writing a resource that
  belongs to a different user must return "not found" so ids cannot be probed
  (the pattern Vishmi uses for students: `findByIdAndRaisedById`).
- **Never store a full bank account number or card number.** Last four
  digits only. `DriverBankAccount` in the payment module does this; the
  shared `drivers` table's own account-number column must not be used for
  payouts.

## 6. Database

- **Datasource.** PostgreSQL `novasys_db` on `localhost:5432`, user
  `postgres`. Password for dev comes from `application.properties`; override
  it with `SPRING_DATASOURCE_PASSWORD` or an untracked
  `application-local.properties` elsewhere. Never commit a real password.
- **Schema is managed by Hibernate** with `spring.jpa.hibernate.ddl-auto=update`.
  That matters:
  - **`ddl-auto=update` cannot add a NOT NULL column** to a table that
    already has rows. It only logs a warning and then does nothing. The app
    starts and the "missing" column stays missing — reads of it fail at
    runtime.
  - **`update` cannot relax NOT NULL** on an existing column.
  - **`update` cannot change a column's type.**
  - So **every new column on a shared entity must be nullable** (`Boolean`,
    not `boolean`; `@Column(nullable = true)` or no `nullable =` at all).
    Handle the NULL case in code.
- **Soft delete.** `Student.active` is a nullable `Boolean`:
  `NULL` or `TRUE` means on service, `FALSE` means removed. Read it through
  `Student.isOnService()`, never directly, so NULL rows (written before the
  column existed) are handled in one place. Three other modules hold NOT
  NULL FKs to the student row, so the row must stay.
- **Tests use in-memory H2.** `src/test/resources/application.properties`
  configures `jdbc:h2:mem:testdb;...`, so `mvnw clean verify` does not need
  PostgreSQL running.

## 7. Known traps

- **`vehicles.year` is a reserved word in H2 2.x.** PostgreSQL accepts it,
  H2 does not. The test JDBC URL ends with `;NON_KEYWORDS=YEAR` so tests can
  still load the full Spring context. Remove that setting only when the
  column is renamed.
- **`driver_pricing` has one entity, in Samani's module**:
  `com.novasys.school.driver.entity.DriverPricing`. A second JPA entity on
  the same table stops the app starting (duplicate entity name, duplicate
  repository bean). Her `price_per_km` is an `Integer` with one row per
  driver (`driver_id` unique), overwritten in place, with no price history.
- **Invoice lines keep their own copy of `rate_per_km`.** The fee formula is
  `round(distance_km × rate_per_km × trip_factor)` with
  `BOTH_TRIPS = 1.0`, `MORNING = 0.6`, `AFTERNOON = 0.6`. The rate is
  **copied onto `PaymentInvoiceLine` when the line is created** and never
  looked up live, because `DriverPricing` has no history — looking it up
  live would silently rewrite old invoices when a driver changes their
  price.

## 8. Commands

Windows PowerShell, from the repo root.

```
.\mvnw.cmd -q -DskipTests compile    # quick compile check
.\mvnw.cmd clean verify              # full build and all tests
.\mvnw.cmd spring-boot:run           # run on http://localhost:8080
```

- The app serves the admin UI at `http://localhost:8080/admin` (sign-in at
  `/admin/sign-in`).
- The parent and driver REST APIs are under `/api/parent/**` and
  `/api/driver/**`; the Flutter apps point at `http://localhost:8080` by
  default.
- `psql` is not on the PATH on Yasiru's machine; see `CLAUDE.local.md`.

## 9. Keeping this file current

Update this file when, and only when, one of these changes:

- who owns a package or feature folder
- a file becomes shared between modules
- a new trap is found that would waste someone else's time
- a convention changes (layering, naming, response shape, security)

Do NOT use this file as a work log. Do not add dated entries, task numbers,
finished features or progress notes. It must stay short enough to read in two
minutes, or nobody will read it and it stops working.

Whoever makes the change updates the file in the same pull request.
