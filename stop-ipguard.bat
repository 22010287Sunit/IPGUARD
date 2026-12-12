@echo off
setlocal EnableExtensions
cd /d "%~dp0"

echo Stopping processes listening on ports 8080 and 5173.
powershell -NoProfile -Command "$listeners = Get-NetTCPConnection -State Listen -LocalPort 8080,5173 -ErrorAction SilentlyContinue; $ids = @($listeners | Select-Object -ExpandProperty OwningProcess -Unique); foreach ($processId in $ids) { & taskkill.exe /PID $processId /T /F }"

taskkill /FI "WINDOWTITLE eq IPGUARD Backend" /T /F >nul 2>&1
taskkill /FI "WINDOWTITLE eq IPGUARD Frontend" /T /F >nul 2>&1

echo IPGUARD app windows have been closed. Docker MySQL was left running.
echo Press any key to close this window.
pause >nul
endlocal
exit /b 0
