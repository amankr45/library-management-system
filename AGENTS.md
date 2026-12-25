# Repository Guidelines

This project is a Java 21 / Spring Boot 4.1.0 Maven application.

## Formatting and Style Checks

All Java formatting and style checks run in strict mode and are bound to the Maven `verify` lifecycle.

- **Auto-format Java sources (Spotless / Google Java Format AOSP)**:
  ```bash
  mvn spotless:apply
  ```
- **Verify Java formatting (strict)**:
  ```bash
  mvn spotless:check
  ```
- **Run Checkstyle linting (strict, `config/checkstyle/checkstyle.xml`)**:
  ```bash
  mvn checkstyle:check
  ```
- **Compile main and test sources**:
  ```bash
  mvn test-compile
  ```
- **Run full verification (tests, Spotless check, and Checkstyle check)**:
  ```bash
  mvn verify
  ```

## Pre-commit Hooks

Install and run local pre-commit guardrails (large file protection, whitespace/EOF hygiene, merge conflict checks, YAML/XML validation, and Maven Spotless check):

- **Install git hooks**:
  ```bash
  pre-commit install
  ```
- **Validate `.pre-commit-config.yaml`**:
  ```bash
  pre-commit validate-config
  ```
- **Run all hooks across the repository**:
  ```bash
  pre-commit run --all-files
  ```

## Guardrails

- Do not commit `*.log` files or build artifacts (ignored via `.gitignore` and blocked by `check-added-large-files`).
- Do not skip hooks or disable Checkstyle/Spotless rules to make a build pass.

## Local Container Build (Cloud Native Buildpacks)

Build the layered, non-root OCI image (`library-management-api`) from a clean checkout using Spring Boot Cloud Native Buildpacks (no `Dockerfile` required):

```bash
mvn spring-boot:build-image -DskipTests
```

(Omit `-DskipTests` if the PostgreSQL test database is already running on `localhost:5435/library_test_db`.)

Verify that the image runs as the non-root `cnb` user and includes Paketo buildpack/SBOM metadata:

```bash
docker inspect --format 'User={{.Config.User}} Created={{.Created}}' library-management-api
docker inspect --format '{{index .Config.Labels "io.buildpacks.lifecycle.metadata"}}' library-management-api
```

## Docker Compose Verification

Compose does not invoke Maven Buildpacks directly, so build the image first with `mvn spring-boot:build-image` and then start the stack:

1. Create a local `.env` file from the template and fill in values (for `JWT_SECRET`, supply a Base64-encoded 256-bit secret):

```bash
cp .env.example .env
```

2. Build the OCI image and start the full stack (`postgres` and `app`):

```bash
mvn spring-boot:build-image -DskipTests
docker compose up -d
```

3. Check service status and logs:

```bash
docker compose ps
docker compose logs -f app
```

4. Tear down the stack when finished:

```bash
docker compose down
```

## Healthcheck Verification

Verify that PostgreSQL and the Spring Boot API both report `healthy`:

```bash
docker inspect --format '{{.State.Health.Status}}' library-postgres
docker inspect --format '{{.State.Health.Status}}' library-app
```

Probe the unauthenticated Spring Boot Actuator health endpoint exposed on host port `8085`:

```bash
curl -fsS http://localhost:8085/actuator/health
```

Expected response:

```json
{"status":"UP"}
```

## Running Tests

### Prerequisites

- **Lint, format, unit, and WebMvc checks**: Java 21 (no Docker or database required).
- **Integration tests and full verification**: Java 21 and a running Docker daemon. Testcontainers automatically starts and stops an ephemeral `postgres:16` container via Spring Boot `@ServiceConnection`—no manually started PostgreSQL instance on `localhost:5435` is required.

### Lint and Format Checks

Run Spotless formatting and Checkstyle checks without Docker or Testcontainers (matches the `lint-and-format` CI job):

```bash
./mvnw --batch-mode --no-transfer-progress spotless:check checkstyle:check
```

### Fast Unit and WebMvc Tests

Run all service, validation, config, security, and `@WebMvcTest` controller suites without Docker (matches the `unit-and-mvc-tests` CI job):

```bash
./mvnw --batch-mode --no-transfer-progress test -Dtest='!*RepositoryTest,!*IntegrationTest,!LibraryApplicationTests,!ActuatorSecurityTest'
```

### Integration Tests and Packaging

Run only `@DataJpaTest` repository tests and `@SpringBootTest` integration tests with Testcontainers PostgreSQL 16 plus Maven packaging, skipping duplicate Spotless and Checkstyle checks (matches the `integration-tests` CI job):

```bash
./mvnw --batch-mode --no-transfer-progress verify -Dtest='*RepositoryTest,*IntegrationTest,LibraryApplicationTests,ActuatorSecurityTest' -Dspotless.check.skip=true -Dcheckstyle.skip=true
```

### Full Local Verification (All Tests, Style Checks & Packaging)

Run the entire test suite, Spotless check, Checkstyle check, and Maven packaging in a single local command:

```bash
./mvnw --batch-mode --no-transfer-progress verify
```

Or concisely for local development:

```bash
./mvnw verify
```
