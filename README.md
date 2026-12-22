# NovaSys

NovaSys is a school transport project. This repository contains the **Admin Web Frontend** and the start of the shared backend for **Admin, Parent and Driver** clients.

The application now has a PostgreSQL database accessed through Spring Data JPA, a vehicle tracking REST API under `/api/tracking`, a WebSocket (STOMP) endpoint for live updates, and admin sign-in with Spring Security. The admin pages (Overview, Students, Driver verification and Reports) still show fixed sample data; they are not yet connected to the database.

## Technology and requirements

- JDK **21** (a full JDK, not just a JRE). Set `JAVA_HOME` to the JDK 21 installation directory and put its `bin` directory on `PATH`.
- Spring Boot, Spring MVC and Thymeleaf, with HTML, CSS and JavaScript for the admin pages.
- Spring Data JPA with PostgreSQL. Tests use an in-memory H2 database instead, so they need no PostgreSQL.
- Spring Security for admin sign-in, and Spring WebSocket for live tracking updates.
- Maven Wrapper is included; a separate Maven installation is not required.
- Internet access is needed for the initial Maven and dependency downloads.

The existing Spring Boot parent version is `4.2.0`. Dependency versions are managed by the existing `pom.xml`; do not change them without team agreement.

## Project structure

```text
pom.xml                             Maven dependencies and Java 21 build configuration
mvnw / mvnw.cmd                     Maven Wrapper for Unix / Windows
.mvn/wrapper/                       Maven Wrapper configuration
src/main/java/com/novasys/school/
  NovasysSchoolBackendApplication.java  Spring Boot entry point
  config/                           Security, admin sign-in and WebSocket configuration
  controller/web/admin/             Admin page controllers and their sample data
  entity/, repository/              Shared JPA entities and Spring Data repositories
  tracking/                         Tracking module: REST controllers, services, DTOs, entities
src/main/resources/
  application.properties            Shared, non-secret application settings
  templates/admin/                  Admin page views
  templates/fragments/              Reusable Thymeleaf fragments (layout, sidebar, header, icons)
  static/css/, static/js/           Page styles and scripts
  static/images/, static/fonts/     Image and font assets
src/test/java/com/novasys/school/    Application tests
src/test/resources/                 Test settings (in-memory H2 database)
target/                            Generated build output (ignored by Git)
```

Empty directories contain `.gitkeep` files so Git can retain the structure when committed. Remove a placeholder when adding real files to that directory.

## MVC architecture

1. A browser requests an admin page, for example `/admin/reports`.
2. Spring MVC routes the request to a web `@Controller` in `controller/web/admin`.
3. The controller adds presentation data to the `Model` and returns a logical view name such as `admin/reports`.
4. Thymeleaf renders `templates/admin/reports.html` inside the shared layout in `templates/fragments`.
5. The browser loads the page's stylesheet and script from `static/css` and `static/js`.

Admin page controllers currently take their data from small sample-data classes next to them. The tracking module follows a separate REST layout: controllers, services and repositories under `tracking/`.

## Admin sign-in

- Every `/admin` page except `/admin/sign-in` needs a signed-in user with the ADMIN role. Other visitors are sent to the sign-in page.
- The first admin account is created at startup from the environment variables `NOVASYS_ADMIN_EMAIL` and `NOVASYS_ADMIN_PASSWORD`. The password must be at least 8 characters, or startup stops with an error. When either variable is missing, no account is created.
- An existing account is never changed: if a user with that email already exists, startup leaves it as it is, even if the password variable differs.
- Real values must never be committed. Set them only in your own environment, never in `application.properties` or any other tracked file.
- "Keep me signed in" lasts only until the application restarts; after a restart, admins sign in again.
- `/`, the static files and the tracking API under `/api/tracking` are still open and need no sign-in.

Example for one PowerShell session (use your own values):

```powershell
$env:NOVASYS_ADMIN_EMAIL = "<your admin email>"
$env:NOVASYS_ADMIN_PASSWORD = "<a password of 8 or more characters>"
.\mvnw.cmd spring-boot:run
```

## Local setup

Open a terminal in this project directory. Verify that Java and Maven both use Java 21:

Windows PowerShell:

```powershell
java -version
.\mvnw.cmd -version
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

macOS / Linux:

```sh
java -version
sh mvnw -version
sh mvnw clean verify
sh mvnw spring-boot:run
```

`spring-boot:run` needs PostgreSQL running locally with a `novasys_db` database; see `application.properties` for the local defaults. Override them with the environment variables `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` rather than editing the file. To run the application without PostgreSQL, use the test settings with the in-memory H2 database: `.\mvnw.cmd spring-boot:test-run` on Windows or `sh mvnw spring-boot:test-run` on macOS/Linux. Data in H2 is lost when the application stops.

Open <http://localhost:8080/>, or <http://localhost:8080/admin/sign-in> for the admin pages. Stop the application with `Ctrl+C`.

`clean verify` compiles, runs tests and packages the application. Tests use H2 and need no PostgreSQL. To run tests alone, use `.\mvnw.cmd test` on Windows or `sh mvnw test` on macOS/Linux. After packaging, you can also run:

```sh
java -jar target/novasys_school_backend-0.0.1-SNAPSHOT.jar
```

If Maven reports the wrong Java version, correct `JAVA_HOME` and `PATH` in your terminal and IDE. If dependency resolution fails, check network access and the team's configured Maven repository; do not silently substitute dependency versions.

## Team development rules

- Work on a task branch, keep changes focused, and submit a pull request for review before merging into the team's main branch.
- Agree database, security and REST API changes with the team before starting them, and keep each change focused on one feature.
- Keep web controllers under `controller/web/admin`, Admin views under `templates/admin`, shared fragments under `templates/fragments`, and browser assets under their respective `static` directories.
- Use Thymeleaf URL expressions such as `@{/css/welcome.css}` for application assets. Keep styling and scripts in separate files. Use semantic HTML and accessible, responsive layouts.
- Keep Java packages under `com.novasys.school` for component scanning. Follow existing naming and formatting conventions; avoid unrelated rewrites.
- Use JDK 21 and the Maven Wrapper locally and in CI. Run `clean verify` before requesting review.
- Coordinate dependency and build configuration changes with the team; preserve current dependency versions.
- Never commit credentials, private keys, tokens or real personal data. Use environment variables or ignored local configuration for secrets. `.gitignore` is a safeguard, not a substitute for reviewing changes.
- Do not commit build output or IDE-specific files. Review `git status` and diffs before staging; commit and push deliberately.
- Before staging, confirm `git rev-parse --show-toplevel` points to the intended project repository. If it points to a parent directory, work from the team's proper clone rather than staging unrelated personal files.
- Update this README when agreed structure or setup steps change.
