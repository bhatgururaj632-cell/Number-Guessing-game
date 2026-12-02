@echo off
setlocal
cd /d "%~dp0"

if not defined JAVA_HOME (
  for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-*") do (
    if exist "%%~fD\bin\javac.exe" set "JAVA_HOME=%%~fD"
  )
)
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"

where java >nul 2>nul
if errorlevel 1 (
  echo Java 17 or newer is required. Install a JDK and try again.
  pause
  exit /b 1
)

where javac >nul 2>nul
if errorlevel 1 (
  echo The Java compiler was not found. Install a JDK 17 or newer and try again.
  pause
  exit /b 1
)

if not exist out mkdir out
javac --add-modules jdk.httpserver -encoding UTF-8 -d out App.java
if errorlevel 1 (
  echo Build failed.
  pause
  exit /b 1
)

java --add-modules jdk.httpserver -cp out App %*
