@echo off
setlocal enabledelayedexpansion
set "ALOFT_HOME=%~dp0.."
set "CP_FILE=%ALOFT_HOME%\aloft-server\target\runtime.cp"
set "DEP_CP="
if exist "%CP_FILE%" set /p DEP_CP=<"%CP_FILE%"
set "FULL_CP=%ALOFT_HOME%\aloft-server\target\classes;%ALOFT_HOME%\aloft-lib\target\classes;%ALOFT_HOME%\aloft-bridge\target\classes;%ALOFT_HOME%\aloft-cli\target\classes;%DEP_CP%"

if "%~1"=="" goto :help
if /i "%~1"=="help" goto :help
if /i "%~1"=="--help" goto :help
if /i "%~1"=="-h" goto :help
if /i "%~1"=="version" (
  echo Aloft CLI 1.0.0 ^(Aloft OS UI 1.0.0^)
  exit /b 0
)
if /i "%~1"=="build" goto :server
if /i "%~1"=="new" goto :server
if /i "%~1"=="dev" goto :server
if /i "%~1"=="migrate" goto :server
if /i "%~1"=="module" goto :server
if /i "%~1"=="add" goto :server
if /i "%~1"=="install" goto :server
if /i "%~1"=="remove" goto :server
if /i "%~1"=="debug" goto :server
if /i "%~1"=="serve" goto :server
if /i "%~1"=="start" goto :server
if /i "%~1"=="stop" goto :server
if /i "%~1"=="status" goto :server
java -cp "%FULL_CP%" io.extendedweb.aloft.cli.Main %*
exit /b %ERRORLEVEL%

:server
java -cp "%FULL_CP%" io.extendedweb.aloft.server.run.Main %*
exit /b %ERRORLEVEL%

:help
echo Aloft CLI v1.0.0 - Full-Stack .aloft Compiler, OS UI and Multi-Target Builder
echo Usage: aloft [version^|new^|dev^|migrate^|build^|module^|add^|install^|remove^|check^|debug^|serve] [options]
exit /b 0
