# Docker MySQL development database

IPGUARD uses a dedicated MySQL 8.4 container for development. This database is separate from any MySQL server installed on Windows. The Compose service publishes container port `3306` on Windows host port `3307`; the existing Windows MySQL on `localhost:3306` is not used or changed by these instructions.

The database and `ipguard_app` account are initialized inside the container from `.env`. The named volume `ipguard_mysql_data` preserves Docker database data across container recreation. The application account is created by the MySQL image for the Docker `ipguard` database and receives database-scoped privileges.

## Configure credentials

From the repository root in PowerShell:

```powershell
Copy-Item .env.example .env
notepad .env
```

Set unique `MYSQL_ROOT_PASSWORD` and `MYSQL_APP_PASSWORD` values in `.env`. These are new Docker-only credentials; do not use or retrieve the password for Windows MySQL. `.env` is ignored by Git.

## Start and inspect

Start just the database:

```powershell
docker compose up -d mysql
docker compose ps
docker compose logs -f mysql
```

Wait until the `mysql` service reports `healthy`. Verify the Docker database and login without contacting Windows MySQL:

```powershell
docker compose exec mysql mysql -u ipguard_app -p ipguard -e "SELECT DATABASE(), @@port, VERSION();"
```

The command prompts for the `MYSQL_APP_PASSWORD` value from `.env`. To see health status and the volume:

```powershell
docker inspect --format='{{.State.Health.Status}}' ipguard-mysql
docker volume inspect ipguard_ipguard_mysql_data
```

Stop the containers and retain database contents:

```powershell
docker compose down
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

The application defaults to `jdbc:mysql://localhost:3307/ipguard`, which is for running Spring Boot directly on Windows. `application.properties` imports `.env` for local development, so after creating `.env` run:

```powershell
mvn spring-boot:run
```

To run the application in Compose, build and start both services:

```powershell
docker compose up --build -d
docker compose logs -f app
```

Compose supplies `jdbc:mysql://mysql:3306/ipguard` to the app and waits for the MySQL health check. Flyway runs automatically at application startup. There are currently no business migrations. Check that Flyway created its history table inside Docker:

```powershell
docker compose exec mysql mysql -u ipguard_app -p ipguard -e "SHOW TABLES LIKE 'flyway_schema_history';"
```

Flyway scripts belong in `src/main/resources/db/migration` and should use names such as `V1__create_initial_tables.sql`. Add business tables only through reviewed Flyway migrations.
