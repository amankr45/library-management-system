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
