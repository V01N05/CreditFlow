@echo off
setlocal enabledelayedexpansion
rem Compiles and runs the JUnit 5 test suite in tests\ (JUnit jars are in lib\).
cd /d "%~dp0"
call build.bat || exit /b 1
if exist build\test-classes rmdir /s /q build\test-classes
mkdir build\test-classes
(for /r tests %%f in (*.java) do (set "p=%%f" & echo "!p:\=/!")) > build\test-sources.txt
javac -encoding UTF-8 -d build\test-classes -cp "build\classes;lib\*" @build\test-sources.txt || exit /b 1
java -cp "build\test-classes;build\classes;lib\*" creditflow.RunAllTests
