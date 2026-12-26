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

## GitHub Rulesets & Branch Protection

Repository branch and tag protection policies are version-controlled under `.github/rulesets/` and synchronized to GitHub via `.github/scripts/sync-rulesets.sh` (requires `jq` and `gh` authenticated with repository Administration permissions).

### Declarative Manifests

- **`.github/rulesets/protect-main.json`** (`~DEFAULT_BRANCH` / `main`): Enforces pull request reviews, blocks branch deletion and force pushes, enables `strict_required_status_checks_policy`, and requires the following GitHub Actions check-runs from `.github/workflows/ci.yml`:
  - `unit-and-mvc-tests`
  - `integration-tests`
- **`.github/rulesets/protect-release-tags.json`** (`refs/tags/v*.*.*`): Blocks unauthorized tag creation, update, and deletion while allowing Repository Admins (`actor_id: 5`, `RepositoryRole`) to bypass for verified `release-container.yml` releases.

### Ruleset Validation, Drift Audit, and Apply Commands

- **Validate manifests offline**:
  ```bash
  .github/scripts/sync-rulesets.sh --validate-local
  ```
- **Audit live GitHub Rulesets for drift** (exits non-zero if any discrepancy is found):
  ```bash
  .github/scripts/sync-rulesets.sh --check
  ```
- **Apply or update GitHub Rulesets idempotently**:
  ```bash
  .github/scripts/sync-rulesets.sh --apply
  ```
- **Verify active rulesets via GitHub API**:
  ```bash
  gh api repos/amankr45/library-management-system/rulesets
  gh api repos/amankr45/library-management-system/rules/branches/main
  ```

### Local CI Parity & Pending Workflow Coordination

- Run the local CI parity commands in [Running Tests](#running-tests) (`./mvnw --batch-mode --no-transfer-progress test -Dtest='!*RepositoryTest,!*IntegrationTest,!LibraryApplicationTests,!ActuatorSecurityTest'` and `./mvnw --batch-mode --no-transfer-progress verify`) before pushing to ensure both required checks pass.
- **Open PR #39 coordination**: When PR #39 merges and introduces the `lint-and-format` job, add `{"context": "lint-and-format", "integration_id": 15368}` to `.github/rulesets/protect-main.json` in the same change set (or immediately upon merge) and re-run `.github/scripts/sync-rulesets.sh --apply` so required checks stay in sync with CI.
