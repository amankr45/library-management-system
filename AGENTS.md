# AGENTS.md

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

Run the Maven test suite (requires PostgreSQL reachable at `localhost:5435/library_test_db` as configured in `src/test/resources/application.properties`):

```bash
mvn test
```
