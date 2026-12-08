# Repository Guidelines

## Project Structure & Module Organization

Product requirements, open questions, glossary, ER design, and Docker database instructions are in `docs/`. `database/current-schema.sql` describes the separate pre-existing Windows MySQL database and creates no tables; do not use it to initialize or modify that installation. Spring Boot infrastructure is at the repository root, and Flyway migrations belong in `src/main/resources/db/migration`.

## Architecture & Domain Rules

The planned v1 stack is a Java 21 / Spring Boot modular monolith with a React and TypeScript frontend, MySQL 8, Maven, Flyway, and Docker Compose. Each pharmaceutical company gets an independent on-premises installation and MySQL database; do not add company/tenant columns or multi-tenant infrastructure in v1. Keep environment settings, database credentials, and storage paths externally configurable. A separately hosted demo installation is planned. Preserve a clean path to future SaaS migration without implementing multi-tenancy now. Preserve source provenance, verification state, and historical observations. Keep patent expiry separate from regulatory exclusivity and SPCs; product-patent links do not prove legal coverage. Legal and launch decisions require qualified professional review. Treat `docs/ER_DIAGRAM.md` as the current working architectural reference, subject to the v1 deployment decision in `docs/PRD.md`, and implement MVP portions incrementally. If unresolved architectural decisions affect implementation, explain the trade-off and ask before making significant structural changes.

## Development Rules

- Build the backend with Java and Spring Boot, use MySQL, Spring Data JPA/Hibernate, and Flyway, and follow layered architecture.
- Change database schema only through Flyway migrations. Use foreign keys and database constraints to protect data integrity.
- Preserve historical patent status observations; never overwrite prior status records.
- Write tests for business rules. Explain architectural decisions before implementing complex features, and avoid unnecessary dependencies.

## Build, Test, and Development Commands

Start the Docker database with `docker compose up -d mysql`; start app plus database with `docker compose up --build -d`. Run Spring Boot locally with `mvn spring-boot:run` after creating `.env` from `.env.example`. The local app connects to `localhost:3307`; the Compose app connects to `mysql:3306`. See `docs/DOCKER_DATABASE.md`. Use Java 21 and Maven. No frontend project exists yet.

## Coding Style & Naming

No formatter or linter is configured yet. Follow standard Java and TypeScript conventions when those projects are introduced. Use descriptive names, keep modules cohesive, and document jurisdiction-specific behavior and data-source assumptions near the relevant implementation.

## Testing Guidelines

There are no tests or coverage requirements in the current repository. The proposed stack names JUnit 5, Mockito, Testcontainers, Vitest, and Playwright; adopt and document them only when configured. Include tests for authorization, audit history, and preservation of superseded observations.

## Commits & Pull Requests

Git metadata and commit history are not available in this checkout, so no repository-specific commit convention could be verified. Use concise imperative commit subjects (for example, `docs: clarify status history requirements`). Pull requests should describe the change, link relevant decisions or issues, summarize validation, and include screenshots for user-facing UI changes.

## Security & Configuration

Never commit credentials, tokens, private legal documents, or customer data. Keep local configuration out of version control and use approved secret management. Treat external counsel access and exports as sensitive, installation-scoped operations.

### 8. Task Scope Control

- Implement only the functionality requested in the current task.
- Do not introduce speculative features or perform unrelated refactoring.
- Do not expand MVP scope without explicit approval.
- Do not replace existing implementations merely because an alternative appears cleaner.
- If a requested change requires modifications outside its apparent scope, explain why before proceeding.
- Identify blockers, unresolved assumptions, and potentially destructive changes before taking action.