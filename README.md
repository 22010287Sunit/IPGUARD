# IPGUARD

IPGUARD is a web workspace for pharmaceutical patent operations. It brings product and patent records, protection observations, legal matters, tasks, deadlines, and verification queues into one installation-scoped system.

The project is aimed at pharmaceutical intellectual property and legal operations teams, including portfolio managers, analysts, internal reviewers, external counsel, administrators, and executive readers. The product requirements describe an initial focus on Indian generic manufacturers operating in the United States.

IPGUARD organizes information and helps people see missing, unverified, stale, or time-sensitive records. It does not decide whether a patent covers a product, provide an autonomous legal opinion, or establish that a product may launch. Patent term and regulatory exclusivity are stored as separate concepts.

## Table of contents

1. [Overview](#1-overview)
2. [Screenshots](#2-screenshots)
3. [Features by module](#3-features-by-module)
4. [Roles and permissions](#4-roles-and-permissions)
5. [Walkthrough: product, patent, matter, and task](#5-walkthrough-product-patent-matter-and-task)
6. [Architecture](#6-architecture)
7. [Tech stack](#7-tech-stack)
8. [Data model](#8-data-model)
9. [Security](#9-security)
10. [Quick start with Docker](#10-quick-start-with-docker)
11. [Local development setup](#11-local-development-setup)
12. [Environment variables](#12-environment-variables)
13. [Project folder structure](#13-project-folder-structure)
14. [Testing](#14-testing)
15. [Troubleshooting](#15-troubleshooting)
16. [Known limitations and future scope](#16-known-limitations-and-future-scope)
17. [How Codex was used](#17-how-codex-was-used)
18. [Disclaimer](#18-disclaimer)

## 1. Overview

Pharmaceutical IP teams coordinate patent-office and regulatory information, product portfolios, counsel work, internal spreadsheets, and deadlines across different sources. That information can be difficult to reconcile: a record may be unverified or stale, sources may disagree, and a patent date is not the same thing as regulatory exclusivity or a legal launch assessment.

IPGUARD provides a structured workspace to:

- Maintain product, portfolio, patent, patent-family, and jurisdiction records.
- Record product–patent associations as operational links.
- Keep patent status, patent term, and protection observations with source and verification context.
- Coordinate legal matters, tasks, and deadlines.
- Review queues for unverified or stale observations, approaching or overdue deadlines, and unassigned tasks.
- Restrict record access using roles and global, portfolio, or matter grants.

The v1 deployment described in the product requirements is a separate, single-tenant installation and MySQL database for each pharmaceutical company. This repository includes a Docker Compose deployment for one installation. It does not implement shared multi-tenant hosting.

## 2. Screenshots

![IPGUARD sign-in page](docs/screenshots/login_page.png)

*Sign-in page for the IPGUARD workspace.*

![Command Center overview](docs/screenshots/CommandCenter.png)

*Command Center summary with verification, deadline, and unassigned-task queues.*

![Legal Matters list](docs/screenshots/LegalMatters.png)

*Legal Matters list showing its filters, matter table, and create-matter action.*

![Administration user list](docs/screenshots/Administration_UserManagement.png)

*User administration table showing account status and scoped role assignments.*

## 3. Features by module

The feature list below reflects the checked-in frontend and backend. A database table or API capability does not necessarily have a corresponding user interface.

### Portfolios

**Purpose:** Group products and patents into access-controlled working portfolios.

**A user can:** Create and browse portfolios, view assigned products and patents, assign existing records, remove assignments, and archive a portfolio, subject to authorization.

**Current limits:** Portfolio assignment is grouping and access scope. It does not establish patent coverage. The interface does not provide portfolio analytics or exports.

### Products

**Purpose:** Maintain the product register used to organize patent and legal work.

**A user can:** Search and page through products, include archived records, create and edit products, open product details, archive products, and add or edit patent associations. Product fields include code, name, ingredient, strength, dosage form, route, and development code.

**Current limits:** Product data is entered by users. Product–patent associations are organizational records and do not establish legal coverage, infringement, restriction, or permission to launch.

### Patents and patent families

**Purpose:** Maintain patent/application records and organize related records.

**A user can:** Create, edit, search, filter by jurisdiction and record kind, and archive patent records. Patent detail pages show identity fields, the selected current status observation and any competing status observations, plus linked product associations. Users can create patent families, add patents as members, and confirm or reject pending family membership.

**Current limits:** Patent status and term observation endpoints and history models exist in the backend, but the browser UI does not provide a general form for entering or verifying those observations. Patent relationship APIs and domain types exist, but there is no relationship-management screen. Family membership does not mean that members share status or dates. No external patent-office ingestion is included.

### Protection Timeline

**Purpose:** Review distinct protection records and their observations without combining patent term and regulatory exclusivity into one date.

**A user can:** Filter protection records by jurisdiction and protection type, include archived records, inspect current and competing protection observations at a selected verification threshold, browse observation history, and inspect related patent term observations through operational product associations.

**Current limits:** The checked-in screen is for review; it has no create, edit, or verification form for protection records or observations. It displays recorded values and histories; it does not calculate legal expiry or launch dates. Product links do not prove legal coverage.

### Legal Matters

**Purpose:** Coordinate matter-level work related to products, patents, and protection records.

**A user can:** Search and filter accessible matters, create and edit matters, choose a matter type and internal owner, set jurisdiction and confidentiality classification, transition a matter between supported states, and link products, patents, or protection records.

**Current limits:** The matter screens do not provide document upload, counsel-firm management, participant management, or a communications chronology. Some of these concepts have database tables in the migration design, but no corresponding workflow is exposed in the current UI.

### Tasks and Deadlines

**Purpose:** Track actionable work and dated items associated with accessible matters, patents, or protection records.

**A user can:** Create and edit tasks, assign active users, change task status through supported transitions, create deadlines, and change deadline status. The dedicated page and matter detail panels provide filters and paginated lists.

**Current limits:** A task must have at least one matter, patent, or protection-record context. The interface does not automatically calculate legal deadlines, business-day adjustments, or holidays. The Command Center deadline queue uses UTC calendar dates and configured warning days.

### Command Center

**Purpose:** Surface operational follow-up from existing records.

**A user can:** Review a summary and read-only queues for verification work, deadlines, and unassigned tasks, then navigate to source records.

**Current limits:** Queue entries cannot be acknowledged, reassigned, or dismissed from the Command Center. Queue dates are evaluated using UTC calendar dates; no legal-calendar or business-day adjustment is applied. Queue membership is filtered by the caller’s authorized scope.

### Administration

**Purpose:** Manage local accounts and role assignments.

**A user can:** Create users, manage role assignments, enable or disable accounts, unlock a locked account, reset a password, and require a password change at next sign-in.

**Current limits:** Role definitions are seeded and fixed in the database. The administration screen is for account and access management, not legal review or approval. A global administrator does not receive <code>VERIFY</code> or <code>APPROVE</code> by default.

### Approvals and Notifications

The Approvals route is a placeholder that says the feature is not included in this release. Notifications is also a placeholder. Approval and notification tables exist in the migration model, but the current application does not expose those workflows in the UI.

## 4. Roles and permissions

The backend seeds the permission keys <code>READ</code>, <code>CREATE_EDIT</code>, <code>VERIFY</code>, <code>APPROVE</code>, <code>EXPORT</code>, and <code>ADMINISTER</code>. The following table is the role-to-permission mapping inserted by the V1 migration:

| Role | Read | Create/edit | Verify | Approve | Export | Administer |
|---|---:|---:|---:|---:|---:|---:|
| <code>ADMIN</code> | Yes | Yes | No | No | Yes | Yes |
| <code>IP_MANAGER</code> | Yes | Yes | Yes | Yes | Yes | No |
| <code>IP_ANALYST</code> | Yes | Yes | No | No | Yes | No |
| <code>LEGAL_REVIEWER</code> | Yes | Yes | Yes | Yes | Yes | No |
| <code>COUNSEL</code> | Yes | Yes | No | No | Yes | No |
| <code>EXEC_VIEWER</code> | Yes | No | No | No | No | No |

The <code>EXPORT</code> permission is seeded for several roles, but there is no export workflow in the current frontend. A permission grant does not by itself mean every listed operation has a user-facing feature.

A role assignment must also have a supported scope. The administration service permits these role/scope combinations:

| Scope | Assignable roles |
|---|---|
| Global | <code>ADMIN</code>, <code>IP_MANAGER</code>, <code>LEGAL_REVIEWER</code>, <code>EXEC_VIEWER</code> |
| Portfolio | <code>IP_MANAGER</code>, <code>IP_ANALYST</code>, <code>LEGAL_REVIEWER</code>, <code>EXEC_VIEWER</code> |
| Matter | <code>COUNSEL</code>, <code>IP_MANAGER</code>, <code>LEGAL_REVIEWER</code>, <code>IP_ANALYST</code> |

Access is based on active, unexpired assignments and the permission attached to the role. Multiple grants add together. Global grants cover the installation; portfolio grants cover records linked to that portfolio; matter grants cover the assigned matter. Matter access can also arise from a portfolio grant when a matter is linked to a product or patent in that portfolio. Matter ownership or participant rows alone do not grant access. Backend checks enforce resource scope; inaccessible detail requests are denied.

## 5. Walkthrough: product, patent, matter, and task

This walkthrough uses the initial administrator created during bootstrap. That account receives a global <code>ADMIN</code> assignment, which includes global <code>CREATE_EDIT</code>. A different account needs the appropriate active, unexpired scoped assignment.

1. **Log in.** Open the app at <code>http://localhost</code> after Docker startup and sign in with the bootstrap administrator email and password configured in <code>.env</code>. The browser route is <code>/login</code>.
2. **Add a product.** Open **Products**, choose **Create product**, and enter the required product code and name. Ingredient, strength, dosage form, route, and development code are available as additional fields. Save the product.
3. **Add a patent.** Open **Patents**, choose **Create patent**, select an active jurisdiction and record kind (<code>APPLICATION</code> or <code>GRANT</code>), and enter the required identifier. Title, applicant, owner, and relevant dates can also be recorded.
4. **Link the product and patent.** Open the product detail page, choose **Add patent association**, select the patent, and provide the association type and available review/source details. The association is explicitly an organizational link; it does not prove legal coverage.
5. **Create a legal matter.** Open **Legal Matters** and choose **Create matter**. Enter a matter number, title, type, active internal owner, confidentiality classification, and opened date. Jurisdiction is optional in the form.
6. **Link records to the matter.** Open the matter and use its linked-records area to associate the product and patent with it. These links place the records in the matter context and do not replace the product–patent association.
7. **Create a task.** In the matter’s **Tasks** area, choose **Create task**, enter a title, and save. The matter is supplied as the task context. You can add an active assignee and move the task through its supported statuses if your role has the required scope.

## 6. Architecture

In the full-stack Compose setup, the browser loads the React application from Nginx and sends same-origin <code>/api/</code> requests through Nginx to Spring Boot. The application uses MySQL and runs Flyway migrations at startup.

~~~mermaid
flowchart LR
    B[Browser] -->|HTTP: app and /api requests| N[Nginx :80]
    N -->|Static React files and SPA fallback| B
    N -->|Reverse proxy /api/*| A[Spring Boot :8080]
    A -->|JDBC and Flyway migrations| DB[(MySQL 8.4 :3306)]
~~~

The root <code>compose.yaml</code> publishes Nginx on <code>127.0.0.1</code> at <code>IPGUARD_HTTP_PORT</code> (default port 80). Spring Boot and MySQL are reachable only inside the Compose network. In local development, Vite runs on port 5173 and proxies <code>/api</code> directly to Spring Boot on port 8080; the development Compose file publishes MySQL on host port 3307.

Flyway owns schema creation and updates. Hibernate is configured with <code>ddl-auto=none</code>.

## 7. Tech stack

Versions below are taken from <code>pom.xml</code>, <code>frontend/package.json</code>, and the Dockerfiles.

| Area | Technology | Version or constraint |
|---|---|---|
| Backend language/runtime | Java | 21 |
| Backend framework | Spring Boot | 3.5.8 |
| Backend build | Maven | 3.9.9 in the Docker build image |
| Persistence | Spring Data JPA / Hibernate | Spring Boot-managed dependency versions |
| Database | MySQL | Docker image tag <code>8.4</code> |
| Schema migration | Flyway | Spring Boot-managed core and MySQL modules |
| Authentication and authorization | Spring Security | Spring Boot-managed dependency version |
| API documentation | springdoc OpenAPI UI | 2.10.1 |
| Frontend | React / React DOM | 19.3.1 |
| Frontend language | TypeScript | 5.9.3 |
| Frontend tooling | Vite | 7.3.8 |
| Frontend component library | Material UI | 7.3.11 |
| Frontend runtime | Node.js | <code>&gt;=22.12.0 &lt;23</code> in package engines; Docker uses Node 22 Alpine |
| Web server / reverse proxy | Nginx | <code>1.30.9-alpine</code> |
| Containers | Docker Compose | Compose file format is used; no Compose CLI version is pinned |
| Backend tests | JUnit via Spring Boot Test, Spring Security Test, Testcontainers MySQL | Test dependencies are declared in <code>pom.xml</code> |

## 8. Data model

The main records are:

- **Identity and scope:** <code>app_user</code>, <code>role</code>, <code>permission</code>, <code>role_permission</code>, and <code>user_role_assignment</code>.
- **Portfolio and product:** <code>portfolio</code>, <code>product</code>, portfolio assignment tables, and <code>product_patent</code>.
- **Patent records:** <code>jurisdiction</code>, <code>patent_record</code>, <code>patent_family</code>, family membership and relationship tables, <code>source_reference</code>, <code>patent_status_observation</code>, and <code>patent_term_observation</code>.
- **Protection:** <code>protection_type</code>, <code>protection_record</code>, <code>protection_product</code>, and <code>protection_observation</code>.
- **Matter work:** <code>legal_matter</code>, matter-to-product/patent/protection link tables, <code>task</code>, <code>task_assignee</code>, and <code>deadline</code>.
- **Traceability:** <code>audit_event</code>, which records actor, action, time, entity, and optional before/after JSON.

Observations preserve history. Corrections point to superseded observations instead of replacing the earlier record. Patent term and regulatory protection observations remain separate.

~~~mermaid
erDiagram
    APP_USER ||--o{ USER_ROLE_ASSIGNMENT : receives
    ROLE ||--o{ USER_ROLE_ASSIGNMENT : assigned_as
    PORTFOLIO ||--o{ PORTFOLIO_PRODUCT : groups
    PRODUCT ||--o{ PORTFOLIO_PRODUCT : belongs_to
    PORTFOLIO ||--o{ PORTFOLIO_PATENT : groups
    PATENT_RECORD ||--o{ PORTFOLIO_PATENT : belongs_to
    PRODUCT ||--o{ PRODUCT_PATENT : associated
    PATENT_RECORD ||--o{ PRODUCT_PATENT : associated
    PATENT_RECORD ||--o{ PATENT_STATUS_OBSERVATION : has
    PATENT_RECORD ||--o{ PATENT_TERM_OBSERVATION : has
    PATENT_RECORD ||--o{ PATENT_FAMILY_MEMBER : member
    PATENT_FAMILY ||--o{ PATENT_FAMILY_MEMBER : groups
    PROTECTION_RECORD ||--o{ PROTECTION_OBSERVATION : has
    PRODUCT ||--o{ PROTECTION_PRODUCT : linked
    PROTECTION_RECORD ||--o{ PROTECTION_PRODUCT : linked
    LEGAL_MATTER ||--o{ MATTER_PRODUCT : links
    PRODUCT ||--o{ MATTER_PRODUCT : linked
    LEGAL_MATTER ||--o{ MATTER_PATENT : links
    PATENT_RECORD ||--o{ MATTER_PATENT : linked
    LEGAL_MATTER o|--o{ TASK : scopes
    TASK ||--o{ TASK_ASSIGNEE : assigned
    APP_USER ||--o{ TASK_ASSIGNEE : assigned_to
    LEGAL_MATTER o|--o{ DEADLINE : scopes
    APP_USER o|--o{ AUDIT_EVENT : performs
~~~

The diagram shows selected relationships. Some links in the schema are optional and are not represented here. The actual schema is managed by the ordered migrations under <code>src/main/resources/db/migration</code>.

## 9. Security

- **Sessions:** Authentication uses a server-side Spring Security session and a <code>JSESSIONID</code> cookie. The cookie is <code>HttpOnly</code> and uses <code>SameSite=Lax</code>. Configure <code>SESSION_COOKIE_SECURE=true</code> when serving behind HTTPS; the code default is <code>false</code>.
- **CSRF:** Spring Security CSRF protection is enabled. The app issues an <code>XSRF-TOKEN</code> cookie for the single-page application and expects the token in the <code>X-XSRF-TOKEN</code> request header for state-changing requests.
- **Password hashing:** Passwords are stored using BCrypt. The password policy requires at least 10 characters, a special character, and no more than 72 UTF-8 bytes.
- **Failed-login lockout:** The default threshold is five failed attempts and can be changed with <code>IPGUARD_SECURITY_MAX_FAILED_LOGINS</code>. Repeated failures lock the account; an administrator can unlock it. Lockout is not described in code as a timed automatic reset.
- **Account status:** Disabled and locked accounts are rejected by the authentication flow. Existing sessions are checked against current account status. Password resets and administrator-required changes require a new password at the next sign-in.
- **Authorization:** The backend checks active assignments and resource context for protected operations. The frontend also hides some actions by role, but it is not the authorization boundary.
- **Audit history:** The application writes audit events for login outcomes, access denials, and audited business changes. Observation corrections preserve superseded rows. Audit rows are written transactionally by the service code that records them; no cryptographic tamper-evidence mechanism is implemented.

Keep <code>.env</code> private. It contains Docker database and bootstrap administrator credentials and is ignored by Git.

## 10. Quick start with Docker

Prerequisites: Git, Docker Engine or Docker Desktop with Docker Compose, and access to this repository.

From a fresh clone, run these commands in PowerShell:

~~~powershell
git clone <repository-url> IPGUARD
Set-Location IPGUARD
Copy-Item .env.example .env
notepad .env
~~~

Set unique values for the two Docker MySQL passwords and the three bootstrap administrator settings:

- <code>MYSQL_ROOT_PASSWORD</code>
- <code>MYSQL_APP_PASSWORD</code>
- <code>BOOTSTRAP_ADMIN_EMAIL</code>
- <code>BOOTSTRAP_ADMIN_DISPLAY_NAME</code>
- <code>BOOTSTRAP_ADMIN_PASSWORD</code>

The values in <code>.env.example</code> are placeholders. Do not commit or share <code>.env</code>.

Build and start the application:

~~~powershell
docker compose up --build -d
docker compose ps
docker compose logs --tail=100 mysql app frontend
~~~

When the services are healthy, open <code>http://localhost</code> and use the bootstrap administrator credentials. If you change <code>IPGUARD_HTTP_PORT</code>, include that port in the URL, for example <code>http://localhost:8081</code>.

On an empty <code>app_user</code> table, Flyway applies the migrations and IPGUARD creates the initial administrator from the bootstrap settings. The root Compose setup publishes only the frontend. MySQL and Spring Boot do not publish host ports. The named database volume is retained by <code>docker compose down</code>.

Useful lifecycle commands:

~~~powershell
docker compose logs -f app
docker compose restart
docker compose stop
docker compose down
~~~

Do not add <code>-v</code> to <code>docker compose down</code> unless you intentionally want to remove the Compose database volume and its data. See [docs/DOCKER_DATABASE.md](docs/DOCKER_DATABASE.md) for the separate Docker database workflows.

## 11. Local development setup

The local workflow runs MySQL in Docker, Spring Boot through Maven, and the React app through Vite.

1. Create and configure the root <code>.env</code> as described in the quick start.
2. Start the development database. This publishes the Docker MySQL service on host port 3307 and does not target a Windows MySQL installation on port 3306.

   ~~~powershell
   docker compose -f compose.dev.yaml up -d mysql
   ~~~

3. In one terminal at the repository root, start Spring Boot:

   ~~~powershell
   mvn spring-boot:run
   ~~~

4. In another terminal, start the frontend:

   ~~~powershell
   Set-Location frontend
   npm ci
   npm run dev -- --host 127.0.0.1 --port 5173 --strictPort
   ~~~

5. Open <code>http://localhost:5173</code>. Vite proxies <code>/api</code> to <code>http://localhost:8080</code> by default. Set <code>VITE_API_PROXY_TARGET</code> in the frontend environment if the backend uses another address.

The Spring Boot local defaults target <code>jdbc:mysql://localhost:3307/ipguard</code>. The root <code>.env</code> is imported for local Spring configuration. Stop the database with <code>docker compose -f compose.dev.yaml down</code>; this keeps the named volume.

The repository also contains <code>start-ipguard.bat</code> and <code>stop-ipguard.bat</code> launcher scripts, but the manual commands above show the individual services and their ports.

## 12. Environment variables

No credential values are included in this table. The root <code>.env</code> is read by Compose and imported by Spring Boot for local development.

| Variable | Required or default | Purpose |
|---|---|---|
| <code>MYSQL_ROOT_PASSWORD</code> | Required by Compose | Password for the Docker MySQL root account. |
| <code>MYSQL_APP_PASSWORD</code> | Required by Compose | Password for the Docker application database account. |
| <code>BOOTSTRAP_ADMIN_EMAIL</code> | Required by Compose | Email for the initial administrator, created only when the application user table is empty. |
| <code>BOOTSTRAP_ADMIN_DISPLAY_NAME</code> | Required by Compose | Display name for that initial administrator. |
| <code>BOOTSTRAP_ADMIN_PASSWORD</code> | Required by Compose | Initial administrator password; later changes to this variable do not reset an existing account. |
| <code>IPGUARD_HTTP_PORT</code> | Optional; defaults to 80 | Host port for the loopback-bound Nginx frontend in <code>compose.yaml</code>. |
| <code>SPRING_DATASOURCE_URL</code> | Optional; local default uses <code>localhost:3307</code> | JDBC URL for Spring Boot. Compose sets the internal MySQL service URL. |
| <code>SPRING_DATASOURCE_USERNAME</code> | Optional; local default is <code>ipguard_app</code> | Database account used by Spring Boot. |
| <code>SPRING_DATASOURCE_PASSWORD</code> | Optional; falls back to <code>MYSQL_APP_PASSWORD</code> | Database password used by Spring Boot. |
| <code>IPGUARD_SECURITY_MAX_FAILED_LOGINS</code> | Optional; defaults to 5 | Failed login attempts before account lockout. Must be at least 1. |
| <code>IPGUARD_COMMAND_CENTER_VERIFICATION_STALENESS_DAYS</code> | Optional; defaults to 90 | Age threshold used by the verification queue. |
| <code>IPGUARD_COMMAND_CENTER_DEADLINE_WARNING_DAYS</code> | Optional; defaults to 14 | Inclusive approaching-deadline window for the Command Center queue. |
| <code>SESSION_COOKIE_SECURE</code> | Optional; defaults to <code>false</code> | Marks the session cookie Secure when enabled; set for HTTPS deployments. |
| <code>VITE_API_PROXY_TARGET</code> | Optional; Vite defaults to <code>http://localhost:8080</code> | Backend target for the frontend development proxy. |

The frontend environment example is <code>frontend/.env.example</code>. The full-stack Compose deployment supplies its frontend and backend connection through the Compose network.

## 13. Project folder structure

~~~text
.
├── database/
│   └── current-schema.sql        # Describes a separate pre-existing Windows MySQL database
├── docs/
│   ├── DOCKER_DATABASE.md
│   ├── ER_DIAGRAM.md
│   ├── GLOSSARY.md
│   ├── OPEN_QUESTIONS.md
│   └── PRD.md
├── frontend/
│   ├── src/
│   │   ├── features/             # Admin, auth, products/patents, families, matters, protection
│   │   ├── layout/
│   │   ├── pages/
│   │   └── routes/
│   ├── Dockerfile
│   └── nginx.conf
├── src/
│   ├── main/java/com/ipguard/    # Spring Boot modules, API, domain, repositories, security
│   ├── main/resources/
│   │   ├── application.properties
│   │   └── db/migration/         # Versioned Flyway SQL migrations
│   └── test/java/com/ipguard/    # JUnit and Spring integration tests
├── compose.dev.yaml              # MySQL for local development, host port 3307
├── compose.yaml                  # Full-stack Docker deployment
├── Dockerfile                    # Spring Boot application image
├── pom.xml                       # Backend build and dependencies
└── README.md
~~~

<code>docs/screenshots/</code> is not present in the current checkout. <code>database/current-schema.sql</code> describes a separate pre-existing Windows MySQL database; it is not used by these Docker Compose workflows and must not be used to initialize or modify that installation.

## 14. Testing

The repository contains 16 Java test source files. They use JUnit/Spring Boot test dependencies; integration tests are configured with Testcontainers and MySQL. Coverage includes authentication and lockout, role assignment and authorization, bootstrap administration, Command Center queues, matter scoping, product/patent associations and portfolios, protection timelines, patent behavior, and Flyway migration groups. <code>CurrentObservationSelectorTest</code> covers observation selection logic.

**Testing status for this README change: not run.** No test command was executed while preparing this document, so this README does not claim that the current test suite passes. The test dependencies and source files are present; a full recent test result was not verified in this pass.

## 15. Troubleshooting

### Port 80 is blocked or already in use

Set <code>IPGUARD_HTTP_PORT</code> in the root <code>.env</code> to an available host port, then recreate/update the stack:

~~~powershell
docker compose up --build -d
~~~

Open <code>http://localhost:&lt;port&gt;</code>, using the port you selected. The Compose port is bound to loopback.

### Docker is not running

Start Docker Desktop or the configured Docker Engine, then check that the daemon responds:

~~~powershell
docker info
~~~

If <code>docker info</code> cannot connect, Compose cannot build or start the services. Once Docker is ready, retry <code>docker compose up --build -d</code>.

### <code>.env</code> is missing or incomplete

From the repository root:

~~~powershell
Copy-Item .env.example .env
notepad .env
~~~

Fill the five required MySQL/bootstrap variables listed above. Compose reports a required variable by name if it is missing. Keep the file private.

### Changing the bootstrap password does not update the administrator

Bootstrap runs only when the <code>app_user</code> table is empty. Editing <code>BOOTSTRAP_ADMIN_PASSWORD</code> after the account exists does not change that account. Use the Administration screen to reset the account password; the reset flow requires the user to choose a new password at their next sign-in. Do not delete a database volume just to reset a password unless you intend to delete all data in that database.

### Local backend cannot connect to MySQL

For the local workflow, check that the development database is running and that Spring Boot is using host port 3307:

~~~powershell
docker compose -f compose.dev.yaml ps
docker compose -f compose.dev.yaml logs --tail=100 mysql
~~~

The full-stack Compose application uses <code>mysql:3306</code> internally instead. The two settings are for different network contexts.

## 16. Known limitations and future scope

- The first deployment target is one independent installation and database per company. Shared multi-tenant hosting and SaaS migration are not implemented.
- Patent, regulatory, and source data entry is manual in the checked-in UI. No external patent, court, or regulatory ingestion integration is present.
- Patent expiry, regulatory exclusivity, and product associations are not legal conclusions. Automated jurisdiction-specific legal calculations and business-day deadline rules are not provided.
- Approvals and Notifications screens are placeholders. Document, document-version, approval, and notification tables exist in migrations, but the current UI does not expose complete workflows for them.
- There is no SSO or MFA implementation.
- The application does not provide a production backup/restore workflow or a security certification.
- Screenshots are not currently checked in under <code>docs/screenshots/</code>.

The PRD and open-questions documents describe possible later scope, including additional jurisdictions and protection mechanisms, stronger audit tamper evidence, integrations, and future deployment evolution. These are plans or unresolved questions, not implemented functionality.

## 17. How Codex was used

Codex assisted with product requirements and architecture planning, repository exploration, Spring Boot and Flyway work, authorization and security, React and TypeScript development, debugging, build and test review, Docker setup, and documentation. The accessible conversation and activity records are summarized in [`docs/evidence-pack/`](docs/evidence-pack/).

The evidence pack is not a complete usage ledger. It covers the records available during capture; per-message timestamps and ChatGPT model, reasoning effort, and token counts could not be verified. Some transcript content was truncated or unavailable. Git history corroborates project changes but does not identify which lines were generated by AI, so no claim is made that all project code was AI-generated.

## 18. Disclaimer

IPGUARD is an operational information workspace. It is not legal advice, a freedom-to-operate opinion, a patent-coverage determination, or launch clearance. Patent expiry, regulatory exclusivity, product–patent associations, and planning dates do not establish a right to launch. Obtain qualified legal review before making legal or launch decisions.
