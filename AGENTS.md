# Repository Guidelines

This project is a Java 21 / Spring Boot 4.1.0 Maven application.

## Formatting and Style Checks

All Java formatting and style checks run in strict mode and are bound to the Maven `verify` lifecycle.

- **Auto-format Java sources (Spotless / Google Java Format AOSP)**:
  ```bash
  ./mvnw spotless:apply
  ```
- **Verify Java formatting (strict)**:
  ```bash
  ./mvnw spotless:check
  ```
- **Run Checkstyle linting (strict, `config/checkstyle/checkstyle.xml`)**:
  ```bash
  ./mvnw checkstyle:check
  ```
- **Compile main and test sources**:
  ```bash
  ./mvnw test-compile
  ```
- **Run full verification (tests, Spotless check, and Checkstyle check)**:
  ```bash
  ./mvnw verify
  ```

## Pre-commit Hooks

Install and run local pre-commit guardrails (large file protection, whitespace/EOF hygiene, merge conflict checks, YAML/XML validation, and Maven Spotless and Checkstyle checks via `./mvnw`):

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

The `pre-commit` CI job in `.github/workflows/ci.yml` enforces the 6 file-hygiene hooks on pull requests and pushes to `main` via `SKIP=spotless-check,checkstyle-check pre-commit run --all-files` (Spotless and Checkstyle run in the `integration-tests` CI job via `./mvnw --batch-mode --no-transfer-progress verify`).

## Guardrails

- Do not commit `*.log` files or build artifacts (ignored via `.gitignore` and blocked by `check-added-large-files`).
- Do not skip hooks or disable Checkstyle/Spotless rules to make a build pass.

## Local Container Build (Cloud Native Buildpacks)

Build the layered, non-root OCI image (`library-management-api`) from a clean checkout using Spring Boot Cloud Native Buildpacks (no `Dockerfile` required):

```bash
./mvnw spring-boot:build-image -DskipTests
```

Verify that the image runs as the non-root `cnb` user and includes Paketo buildpack/SBOM metadata:

```bash
docker inspect --format 'User={{.Config.User}} Created={{.Created}}' library-management-api
docker inspect --format '{{index .Config.Labels "io.buildpacks.lifecycle.metadata"}}' library-management-api
```

## Docker Compose Verification

Compose does not invoke Maven Buildpacks directly, so build the image first with `./mvnw spring-boot:build-image` and then start the stack:

1. Create a local `.env` file from the template and fill in values (for `JWT_SECRET`, supply a Base64-encoded 256-bit secret):

```bash
cp .env.example .env
```

2. Build the OCI image and start the full stack (`postgres` and `app`):

```bash
./mvnw spring-boot:build-image -DskipTests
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

- **Unit and WebMvc tests**: Java 21 (no Docker or database required).
- **Integration tests and full verification**: Java 21 and a running Docker daemon. Testcontainers automatically starts and stops an ephemeral `postgres:16` container via Spring Boot `@ServiceConnection`—no manually started PostgreSQL instance on `localhost:5435` is required.

### Fast Unit and WebMvc Tests

Run all service, validation, config, security, and `@WebMvcTest` controller suites without Docker (matches the `unit-and-mvc-tests` CI job):

```bash
./mvnw --batch-mode --no-transfer-progress test -Dtest='!*RepositoryTest,!*IntegrationTest,!LibraryApplicationTests,!ActuatorSecurityTest'
```

### Full Verification (Unit, Repository, Integration Tests & Packaging)

Run the full test suite (including `@DataJpaTest` repository tests, `@SpringBootTest` integration tests with Testcontainers PostgreSQL 16, and Maven packaging; matches the `integration-tests` CI job):

```bash
./mvnw --batch-mode --no-transfer-progress verify
```

Or concisely for local development:

```bash
./mvnw verify
```
