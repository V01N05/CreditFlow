@echo off
rem Compiles CreditFlow (code\) into build\classes. Requires JDK 11+.
cd /d "%~dp0"
if exist build\classes rmdir /s /q build\classes
mkdir build\classes
dir /s /b code\*.java > build\sources.txt
javac -encoding UTF-8 -d build\classes @build\sources.txt || exit /b 1
echo Built -^> build\classes
