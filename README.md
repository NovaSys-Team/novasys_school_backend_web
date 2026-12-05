# NovaSys

NovaSys is a school transport project. This repository contains the **Admin Web Frontend** and will later host the shared backend for **Admin, Parent and Driver** clients.

The current phase is frontend development only. The application serves a temporary welcome page at `/`. No Admin modules, database connections, authentication, REST APIs or backend business logic are implemented.

## Technology and requirements

- JDK **21** (a full JDK, not just a JRE). Set `JAVA_HOME` to the JDK 21 installation directory and put its `bin` directory on `PATH`.
- Spring Boot, Spring MVC and Thymeleaf, with HTML, CSS and JavaScript for frontend work.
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
  controller/web/admin/
    WelcomeController.java          GET /, returning the admin/welcome view
src/main/resources/
  application.properties            Shared, non-secret application settings
  templates/
    admin/welcome.html              Temporary Admin frontend welcome view
    fragments/                      Future reusable Thymeleaf fragments
  static/
    css/welcome.css                 Welcome page styling
    js/                             Future browser-side JavaScript
    images/                         Image assets
    fonts/                          Font assets
src/test/java/com/novasys/school/    Application tests
target/                            Generated build output (ignored by Git)
```

Empty directories contain `.gitkeep` files so Git can retain the structure when committed. Remove a placeholder when adding real files to that directory.

## MVC architecture

1. A browser requests `/`.
2. Spring MVC routes the request to `WelcomeController`, a web `@Controller`.
3. The controller returns the logical view name `admin/welcome`.
4. Thymeleaf renders `templates/admin/welcome.html` as HTML.
5. The browser loads the stylesheet from `/css/welcome.css` under `static/css`.

Controllers handle page navigation and may later pass presentation data through a Spring `Model`. Templates define the views; CSS, JavaScript and images belong in `static`. No domain model or backend business layer is needed for this initial page. Future shared backend work will be designed separately when that phase begins.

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

Open <http://localhost:8080/>. Stop the application with `Ctrl+C`.

`clean verify` compiles, runs tests and packages the application. To run tests alone, use `.\mvnw.cmd test` on Windows or `sh mvnw test` on macOS/Linux. After packaging, you can also run:

```sh
java -jar target/novasys_school_backend-0.0.1-SNAPSHOT.jar
```

If Maven reports the wrong Java version, correct `JAVA_HOME` and `PATH` in your terminal and IDE. If dependency resolution fails, check network access and the team's configured Maven repository; do not silently substitute dependency versions.

## Team development rules

- Work on a task branch, keep changes focused, and submit a pull request for review before merging into the team's main branch.
- Keep this phase limited to the Admin frontend. Do not introduce actual Admin modules, databases, authentication, REST endpoints or business logic as part of initialization.
- Keep web controllers under `controller/web/admin`, Admin views under `templates/admin`, shared fragments under `templates/fragments`, and browser assets under their respective `static` directories.
- Use Thymeleaf URL expressions such as `@{/css/welcome.css}` for application assets. Keep styling and scripts in separate files. Use semantic HTML and accessible, responsive layouts.
- Keep Java packages under `com.novasys.school` for component scanning. Follow existing naming and formatting conventions; avoid unrelated rewrites.
- Use JDK 21 and the Maven Wrapper locally and in CI. Run `clean verify` before requesting review.
- Coordinate dependency and build configuration changes with the team; preserve current dependency versions during frontend initialization.
- Never commit credentials, private keys, tokens or real personal data. Use environment variables or ignored local configuration for secrets. `.gitignore` is a safeguard, not a substitute for reviewing changes.
- Do not commit build output or IDE-specific files. Review `git status` and diffs before staging; commit and push deliberately.
- Before staging, confirm `git rev-parse --show-toplevel` points to the intended project repository. If it points to a parent directory, work from the team's proper clone rather than staging unrelated personal files.
- Update this README when agreed structure or setup steps change.
