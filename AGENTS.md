# AGENTS.md

## Local Verification

This project uses Java 21, Maven Wrapper (`./mvnw`, pinned to Maven `3.9.16`), and PostgreSQL 16 for integration and repository tests.

### Prerequisites

- Java 21 (Temurin or OpenJDK 21)
- Docker (to run the PostgreSQL 16 test database)

### 1. Start PostgreSQL 16

The test suite (`src/test/resources/application.properties`) connects to PostgreSQL at `jdbc:postgresql://localhost:5435/library_test_db` with user `libraryuser` and password `librarypass`.

Start a local PostgreSQL 16 container matching CI:

```bash
docker run -d \
  --name library-test-postgres \
  -e POSTGRES_DB=library_test_db \
  -e POSTGRES_USER=libraryuser \
  -e POSTGRES_PASSWORD=librarypass \
  -p 5435:5432 \
  postgres:16
```

Wait until PostgreSQL is ready:

```bash
until docker exec library-test-postgres pg_isready -U libraryuser -d library_test_db; do
  sleep 1
done
```

### 2. Run Build and Test Verification

Run the exact verification command executed by `.github/workflows/ci.yml`:

```bash
./mvnw --batch-mode --no-transfer-progress verify
```

For interactive local runs, you can also run:

```bash
./mvnw verify
```

### 3. Clean Up PostgreSQL Container

When finished testing, stop and remove the temporary container:

```bash
docker rm -f library-test-postgres
```
