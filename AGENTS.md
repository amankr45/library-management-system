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

## Local Container Build

Build the multi-stage container image from a clean checkout (no host `target/` artifacts required):

```bash
docker build -t library-management-api .
```

Verify that the runtime container executes as a non-root user:

```bash
docker run --rm --entrypoint id library-management-api
```

## Docker Compose Verification

1. Create a local `.env` file from the template and fill in values (for `JWT_SECRET`, supply a Base64-encoded 256-bit secret):

```bash
cp .env.example .env
```

2. Build and start the full stack (`postgres` and `app`):

```bash
docker compose up --build -d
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

Run the Maven test suite (requires PostgreSQL reachable at `localhost:5435/library_test_db` as configured in `src/test/resources/application.properties`):

```bash
mvn test
```
