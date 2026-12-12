# IPGUARD

## Windows development launcher

The launcher starts the root Maven backend and the Vite frontend in separate windows. It expects a configured .env file and an already-running MySQL service at 127.0.0.1:3307. The launcher does not manage Docker.

### Start

1. Copy .env.example to .env and set MYSQL_APP_PASSWORD.
2. Start MySQL if needed with docker compose up -d mysql.
3. Double-click start-ipguard.bat from the repository root.
4. Open http://localhost:5173. The backend is at http://localhost:8080.

The launcher prefers mvnw.cmd when present and otherwise uses Maven from PATH. It checks Java, Maven, curl, Node, npm, the database port, and the .env key. It warns about Java versions other than 21 and Node versions outside the frontend requirement of 22.12 or later in the 22.x line. It runs npm ci only when frontend/node_modules is missing. Backend readiness is checked before the frontend starts.

### Manual start

With .env configured and MySQL running, open a terminal in the repository root and run:

    mvn spring-boot:run

In a second terminal, run:

    cd frontend
    npm ci
    npm run dev -- --port 5173 --strictPort

Run npm ci only the first time or after dependencies change. Stop each manual process with Ctrl+C in its terminal.

### Stop the launcher

Double-click stop-ipguard.bat. It terminates process trees listening on ports 8080 and 5173 and closes the titled IPGUARD windows. It leaves Docker MySQL running. This also stops any other application currently using either port.

### Common startup errors

- **Missing .env or MYSQL_APP_PASSWORD:** copy .env.example to .env and set the key without sharing its value.
- **MySQL is unreachable:** start it with docker compose up -d mysql, then retry the launcher.
- **Java or Maven is missing:** install Java 21 and Maven, or add them to PATH.
- **Node version warning:** install Node 22.12 or later in the 22.x line, as required by frontend/package.json.
- **npm dependency installation fails:** check network access and npm output, then run npm ci from frontend.
- **Port 8080 or 5173 is occupied:** close the other application or use stop-ipguard.bat if it is safe to stop both listeners.
- **Backend readiness times out:** inspect the backend window for MySQL connectivity, Flyway, or application startup errors.
