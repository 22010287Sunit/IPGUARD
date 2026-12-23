@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "ROOT=%CD%"

echo ============================================================
echo IPGUARD Windows Development Launcher
echo ============================================================

if not exist "pom.xml" goto missing_pom
if not exist ".env" goto missing_env
if not exist "frontend\package.json" goto missing_frontend

powershell -NoProfile -Command "if (Select-String -LiteralPath '.env' -Pattern '^\s*MYSQL_APP_PASSWORD\s*=\s*\S' -Quiet) { exit 0 } else { exit 1 }" >nul 2>&1
if errorlevel 1 goto missing_password

where java >nul 2>&1
if errorlevel 1 goto missing_java

rem Read only the line containing " version " so the last "Server VM" line is not picked up.
set "JAVA_VERSION="
for /f "tokens=3" %%V in ('java -version 2^>^&1 ^| findstr /i /c:" version "') do set "JAVA_VERSION=%%~V"
if not defined JAVA_VERSION echo [WARNING] Java version could not be read. Java 21 is recommended.
if defined JAVA_VERSION if not "%JAVA_VERSION:~0,2%"=="21" echo [WARNING] Java version %JAVA_VERSION% detected. Java 21 is recommended.

set "MVN_COMMAND="
if exist "mvnw.cmd" set "MVN_COMMAND=mvnw.cmd"
if defined MVN_COMMAND goto have_maven
where mvn >nul 2>&1
if errorlevel 1 goto missing_maven
set "MVN_COMMAND=mvn"
:have_maven

where curl.exe >nul 2>&1
if errorlevel 1 goto missing_curl
where node >nul 2>&1
if errorlevel 1 goto missing_node
where npm >nul 2>&1
if errorlevel 1 goto missing_npm

set "NODE_VERSION="
for /f "tokens=1" %%V in ('node --version') do set "NODE_VERSION=%%V"
set "NODE_VERSION=%NODE_VERSION:~1%"
powershell -NoProfile -Command "if ([version]'%NODE_VERSION%' -ge [version]'22.12.0' -and [version]'%NODE_VERSION%' -lt [version]'23.0.0') { exit 0 } else { exit 1 }" >nul 2>&1
if errorlevel 1 echo [WARNING] Node version %NODE_VERSION% detected. frontend/package.json requires Node 22.12 or later in 22.x.

call :TCP_CHECK 3307
if errorlevel 1 goto mysql_not_ready

rem ---------------- Backend ----------------
set "BACKEND_STATUS="
for /f %%C in ('curl.exe --silent --connect-timeout 1 --max-time 2 --output NUL --write-out "%%{http_code}" http://localhost:8080/api/auth/me') do set "BACKEND_STATUS=%%C"
if "%BACKEND_STATUS%"=="200" goto backend_ready
if "%BACKEND_STATUS%"=="401" goto backend_ready
call :TCP_CHECK 8080
if not errorlevel 1 goto backend_port_in_use

echo Starting the backend in a separate window.
rem "ver" resets ERRORLEVEL to 0 so a stale value from TCP_CHECK is not mistaken for a start failure.
ver >nul
start "IPGUARD Backend" cmd /k "cd /d ""%ROOT%"" && %MVN_COMMAND% spring-boot:run"
if errorlevel 1 goto backend_launch_failed

echo Waiting for backend readiness at http://localhost:8080/api/auth/me.
set "WAITED=0"
set "NEXT_PROGRESS=30"
:wait_backend
set "BACKEND_STATUS="
for /f %%C in ('curl.exe --silent --connect-timeout 1 --max-time 2 --output NUL --write-out "%%{http_code}" http://localhost:8080/api/auth/me') do set "BACKEND_STATUS=%%C"
if "%BACKEND_STATUS%"=="200" goto backend_ready
if "%BACKEND_STATUS%"=="401" goto backend_ready
if %WAITED% GEQ %NEXT_PROGRESS% call :show_progress
timeout /t 1 /nobreak >nul
set /a WAITED+=1
if %WAITED% GEQ 240 goto backend_timeout
goto wait_backend

:backend_ready
echo Backend is ready on port 8080.

rem ---------------- Frontend ----------------
set "FRONTEND_PROBE=%TEMP%\ipguard-frontend-%RANDOM%-%RANDOM%.html"
set "FRONTEND_STATUS="
for /f %%C in ('curl.exe --silent --connect-timeout 1 --max-time 2 --output "%FRONTEND_PROBE%" --write-out "%%{http_code}" http://localhost:5173/') do set "FRONTEND_STATUS=%%C"
if "%FRONTEND_STATUS%"=="000" goto check_frontend_port
if not "%FRONTEND_STATUS%"=="200" goto frontend_other_app
findstr /I /C:"<title>IPGUARD</title>" "%FRONTEND_PROBE%" >nul
if errorlevel 1 goto frontend_other_app
del /q "%FRONTEND_PROBE%" >nul 2>&1
echo IPGUARD frontend is already answering on port 5173. Reusing it.
goto launch_complete

:check_frontend_port
del /q "%FRONTEND_PROBE%" >nul 2>&1
call :TCP_CHECK 5173
if not errorlevel 1 goto frontend_port_in_use

if exist "%ROOT%\frontend\node_modules" goto start_frontend
echo Frontend dependencies are missing. Running npm ci.
cd /d "%ROOT%\frontend"
call npm ci
if errorlevel 1 goto npm_install_failed
cd /d "%ROOT%"

:start_frontend
echo.
echo ============================================================
echo Starting IPGUARD Frontend
echo ============================================================

if not exist "%ROOT%\frontend\node_modules" goto npm_install_failed

ver >nul
start "IPGUARD Frontend" /D "%ROOT%\frontend" cmd.exe /k "npm run dev -- --host 127.0.0.1 --port 5173 --strictPort"
if errorlevel 1 goto frontend_launch_failed

echo Frontend launch command submitted.
echo Waiting for Vite development server...
set "FWAITED=0"
:wait_frontend
call :TCP_CHECK 5173
if not errorlevel 1 goto frontend_ready
timeout /t 1 /nobreak >nul
set /a FWAITED+=1
if %FWAITED% GEQ 60 goto frontend_slow
goto wait_frontend

:frontend_ready
echo Frontend is ready on port 5173.
goto launch_complete

:frontend_slow
echo [WARNING] Frontend did not open port 5173 within 60 seconds.
echo Check the "IPGUARD Frontend" window for errors.

:launch_complete
echo.
echo IPGUARD launcher completed.
echo Frontend URL http://localhost:5173
echo Backend URL  http://localhost:8080
endlocal
exit /b 0

rem ---------------- Subroutines ----------------
:TCP_CHECK
powershell -NoProfile -Command "$client = New-Object System.Net.Sockets.TcpClient; try { $client.Connect('127.0.0.1', %1); exit 0 } catch { exit 1 } finally { $client.Close() }" >nul 2>&1
exit /b %errorlevel%

:show_progress
echo Backend startup is still in progress at about %WAITED% seconds.
set /a NEXT_PROGRESS+=30
exit /b 0

rem ---------------- Error handlers ----------------
:missing_pom
echo [ERROR] pom.xml was not found beside this launcher.
goto failed
:missing_env
echo [ERROR] .env was not found. Copy .env.example to .env and configure it.
goto failed
:missing_password
echo [ERROR] MYSQL_APP_PASSWORD is missing or empty in .env.
goto failed
:missing_frontend
echo [ERROR] frontend/package.json was not found.
goto failed
:missing_java
echo [ERROR] Java was not found on PATH. Install Java 21 and retry.
goto failed
:missing_maven
echo [ERROR] Maven was not found and mvnw.cmd is not present.
goto failed
:missing_curl
echo [ERROR] curl.exe was not found on PATH.
goto failed
:missing_node
echo [ERROR] Node was not found on PATH. Install Node 22.x and retry.
goto failed
:missing_npm
echo [ERROR] npm was not found on PATH. Repair the Node.js installation and retry.
goto failed
:mysql_not_ready
echo [ERROR] MySQL is not reachable at 127.0.0.1 port 3307.
echo Start the database first with docker compose -f compose.dev.yaml up -d mysql.
goto failed
:backend_port_in_use
echo [ERROR] Port 8080 is occupied, but IPGUARD did not answer with HTTP 200 or 401.
echo Stop the other application on port 8080 and retry.
goto failed
:backend_launch_failed
echo [ERROR] The backend window could not be started.
goto failed
:backend_timeout
echo [ERROR] The backend did not become ready within about 240 seconds.
echo Check the backend window for database or startup errors.
goto failed
:frontend_other_app
del /q "%FRONTEND_PROBE%" >nul 2>&1
echo [ERROR] Another application answered on port 5173.
echo Stop it before starting IPGUARD.
goto failed
:frontend_port_in_use
echo [ERROR] Port 5173 is occupied, but the IPGUARD frontend did not answer.
echo Stop the other application on port 5173 and retry.
goto failed
:npm_install_failed
echo [ERROR] npm ci failed or node_modules is missing. Review the npm output and retry.
goto failed
:frontend_launch_failed
echo [ERROR] The frontend window could not be started.
goto failed
:failed
echo.
pause
endlocal
exit /b 1