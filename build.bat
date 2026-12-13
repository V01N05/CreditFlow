@echo off
setlocal enabledelayedexpansion
rem Compiles CreditFlow (code\) into build\classes. Requires JDK 11+.
cd /d "%~dp0"
where javac >nul 2>nul || (
  echo javac was not found. Install a JDK 11 or newer, e.g. from https://adoptium.net, then open a new window.
  exit /b 1
)
if exist build\classes rmdir /s /q build\classes
mkdir build\classes
rem Quoted, forward-slash paths so folders with spaces work.
(for /r code %%f in (*.java) do (set "p=%%f" & echo "!p:\=/!")) > build\sources.txt
javac -encoding UTF-8 -d build\classes @build\sources.txt || (
  echo Compilation failed. CreditFlow needs JDK 11 or newer - check with: javac -version
  exit /b 1
)
echo Built -^> build\classes
