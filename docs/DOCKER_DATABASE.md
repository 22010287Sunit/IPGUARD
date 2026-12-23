# Docker database workflows

IPGUARD has a production-style full-stack Compose configuration in the repository-root `compose.yaml` and a separate local-development MySQL configuration in `compose.dev.yaml`. Both use a dedicated MySQL 8.4 container, separate from any MySQL server installed on Windows. Only the development configuration publishes container port `3306` on Windows host port `3307`; it does not use or change Windows MySQL on `localhost:3306`.

The database and `ipguard_app` account are initialized inside the container from `.env`. The local-development named volume `ipguard_mysql_data` preserves its data across container recreation. Production-style Compose uses a separate project-scoped `submission_mysql_data` volume. The application account is created by the MySQL image for the Docker `ipguard` database and receives database-scoped privileges.

## Configure credentials

From the repository root in PowerShell:

```powershell
Copy-Item .env.example .env
notepad .env
```

Set unique `MYSQL_ROOT_PASSWORD` and `MYSQL_APP_PASSWORD` values in `.env`. These are new Docker-only credentials; do not use or retrieve the password for Windows MySQL. Set `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_DISPLAY_NAME`, and a strong, unique `BOOTSTRAP_ADMIN_PASSWORD` as well. Compose requires all five values and reports the missing variable by name. `.env` is ignored by Git; never commit these credentials.

The bootstrap settings are used only to create the initial administrator when the application user table is empty. On later starts, they do not change the existing administrator or reset its password. Keep the bootstrap password available for the initial setup, then protect it like any other administrator credential.

## Start and inspect

Start just the local-development database:

```powershell
docker compose -f compose.dev.yaml up -d mysql
docker compose -f compose.dev.yaml ps
docker compose -f compose.dev.yaml logs -f mysql
```

Wait until the `mysql` service reports `healthy`. Verify the Docker database and login without contacting Windows MySQL:

```powershell
docker compose -f compose.dev.yaml exec mysql mysql -u ipguard_app -p ipguard -e "SELECT DATABASE(), @@port, VERSION();"
```

The command prompts for the `MYSQL_APP_PASSWORD` value from `.env`. To see health status and the volume:

```powershell
docker inspect --format='{{.State.Health.Status}}' ipguard-mysql
docker volume inspect ipguard_ipguard_mysql_data
```

Stop the containers and retain database contents:

```powershell
docker compose -f compose.dev.yaml down
```

Do not use `docker compose down -v` unless you intentionally want to erase the Docker database volume. None of these commands target the Windows MySQL service.

## MySQL Workbench

Create a new Standard TCP/IP connection with:

- Connection name: `IPGUARD Docker (3307)`
- Hostname: `127.0.0.1`
- Port: `3307`
- Username: `ipguard_app`
- Password: the Docker-only `MYSQL_APP_PASSWORD` in `.env`
- Default schema: `ipguard`

Keep a separate Workbench connection for the existing Windows MySQL (typically `localhost:3306`). Confirm the port is `3307` before using this Docker connection.

## Run Spring Boot and Flyway

The application defaults to `jdbc:mysql://localhost:3307/ipguard`, which is for running Spring Boot directly on Windows. `application.properties` imports `.env` for local development. Start the local database as described above, then run:

```powershell
mvn spring-boot:run
```

## Full-stack Compose startup

The root Compose configuration builds the production React bundle into an Nginx image, starts the Spring Boot app and MySQL, and publishes only the frontend on host port `80` by default. Set `IPGUARD_HTTP_PORT` in `.env` if that port is occupied. Use `docker compose up --build -d`, then open `http://localhost`. The app and database remain private to the Compose network. `frontend/nginx.conf` serves the SPA and proxies `/api/` to the backend on the same origin; browser cookies and CSRF headers therefore use the existing same-origin contract without CORS changes.

Start the full stack:

```powershell
docker compose up --build -d
docker compose ps
docker compose logs -f mysql app frontend
```

Compose supplies `jdbc:mysql://mysql:3306/ipguard`, the database password, and all three bootstrap administrator settings to the app, and waits for MySQL health before starting it. The frontend waits for the backend health check, which accepts the expected unauthenticated HTTP 401 response as an indication that Spring Boot is ready. Flyway runs the repository migrations automatically at application startup. The migration set currently contains:

- V1: authentication, roles, audit, and portfolio foundations
- V2: products, patents, patent families, relationships, and status/term observations
- V3: protection records and observations
- V4: account status
- V5: login lockout and required password change
- V6: legal matters, tasks, documents, and deadlines
- V7: approvals and notifications
- V8: role assignment uniqueness

Check the applied versions and status from the Docker database:

```powershell
docker compose exec mysql mysql -u ipguard_app -p ipguard -e "SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
```

Flyway scripts belong in `src/main/resources/db/migration` and should use versioned names such as `V9__description.sql`. Add business schema changes only through reviewed Flyway migrations; do not edit an already-applied migration to change a deployed database.
