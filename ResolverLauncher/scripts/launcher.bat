@echo off
rem
rem Windows: double-click to open the resolver launcher window.
rem

cd /d "%~dp0"

where javaw >nul 2>nul
if errorlevel 1 (
  echo Java 17 or newer is required. Please install it first, e.g. from https://adoptium.net/
  pause
  exit /b 1
)

start "" javaw -cp "lib\*" org.icpc.tools.resolver.launcher.Main %*
