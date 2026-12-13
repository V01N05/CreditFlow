@echo off
rem Opens the CreditFlow desktop app. Pass --train to retrain, --evaluate to print metrics.
cd /d "%~dp0"
if not exist build\classes\creditflow call build.bat || exit /b 1
java -cp build\classes creditflow.Main %*
