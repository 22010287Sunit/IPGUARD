# IPGUARD

IPGUARD is a workspace for pharmaceutical patent operations. This is the certificate MVP; its screens support operational planning and do not provide legal advice or launch clearance.

## Production-style submission startup

Prerequisites: Git and Docker Desktop with Docker Compose. In PowerShell, clone the repository using your repository URL, then configure the private environment file:

```powershell
git clone <repository-url> IPGUARD
Set-Location IPGUARD
Copy-Item .env.example .env
notepad .env
```

Set unique values for `MYSQL_ROOT_PASSWORD`, `MYSQL_APP_PASSWORD`, `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_DISPLAY_NAME`, and `BOOTSTRAP_ADMIN_PASSWORD`. `IPGUARD_HTTP_PORT` defaults to `80`; change it if that host port is already in use. Do not share or commit `.env`; Git ignores it.

Build and start the frontend web server, Spring Boot app, and MySQL:

```powershell
docker compose up --build -d
docker compose ps
docker compose logs --tail=100 mysql app frontend
```

Open [http://localhost](http://localhost) and sign in with the configured bootstrap email and password. If you changed `IPGUARD_HTTP_PORT`, use `http://localhost:<port>`. On an empty database, Flyway applies the migrations and the app creates the initial administrator from the three `BOOTSTRAP_ADMIN_*` settings. Later changes to those settings do not update an existing account.

The production-style Compose project publishes only the frontend on host port `80` by default (loopback only). MySQL and Spring Boot are reachable inside the Compose network; neither has a host port. The persistent `submission_mysql_data` volume is separate from the development database volume.

Inspect, restart, stop, and remove containers with:

```powershell
docker compose ps
docker compose logs -f app
docker compose restart
docker compose stop
docker compose down
```

`docker compose down` retains the database volume. Do not add `-v` unless you intentionally want to delete the submission database.

For a clean isolated startup check, choose a project name that has never been used on this machine:

```powershell
docker compose -p ipguard-release-check up --build -d
docker compose -p ipguard-release-check ps
docker compose -p ipguard-release-check logs --tail=100 mysql app frontend
docker compose -p ipguard-release-check down
```

Compose scopes the submission volume to that project name, separate from the default and development volumes. Reusing a project name reuses its existing database; `down` retains it.

## Windows local development

The local workflow keeps Spring Boot under Maven, React under Vite, and MySQL on host port `3307`. The Windows launcher remains unchanged. From the repository root:

```powershell
docker compose -f compose.dev.yaml up -d mysql
start-ipguard.bat
```

The launcher serves Vite at [http://localhost:5173](http://localhost:5173) and starts the Maven backend on `http://localhost:8080`. Vite continues proxying `/api` to port `8080`. The local MySQL data remains in the existing `ipguard_mysql_data` volume. Stop the launcher with `stop-ipguard.bat`; stop the local MySQL container with `docker compose -f compose.dev.yaml down` (the database volume is retained).

For manual development instead of the launcher, use Java 21, Maven, and Node.js 22.12 or later in the 22.x line. Start the database with the command above, then run `mvn spring-boot:run` from the repository root and, in a second terminal, run:

```powershell
Set-Location .\frontend
npm ci
npm run dev -- --host 127.0.0.1 --port 5173 --strictPort
```

## What works in the UI

- Command Center verification, deadline, and unassigned-task queues.
- Portfolios, products, patents, and patent families.
- Protection timeline and legal matters.
- Tasks and deadlines.
- User and role administration for authorized administrators.

## Known limitations

- Approvals and Notifications are placeholder screens in this release.
- Records and source references are entered manually; there is no external patent, court, or regulatory data ingestion, email/calendar integration, or bulk spreadsheet upload.
- There is no SSO or MFA. Local accounts use password sign-in.
- Deadline and protection displays are planning aids. Automated legal-rule calculations, business-day adjustments, legal opinions, and launch clearance are not provided.
- Production security certification, backup/restore operations, and deployment hardening are outside this MVP.

## Configuration and database

Production-style Compose uses MySQL 8.4 and runs Flyway automatically when the backend starts. Hibernate does not create or update the schema. The database container is not published to the host in this configuration. For local database access on port `3307`, use `compose.dev.yaml`. See [docs/DOCKER_DATABASE.md](docs/DOCKER_DATABASE.md) for database details.
