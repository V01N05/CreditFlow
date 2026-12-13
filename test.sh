#!/usr/bin/env bash
# Compiles and runs the JUnit 5 test suite in tests/ (JUnit jars are in lib/).
set -e
cd "$(dirname "$0")"
./build.sh
SEP=":"
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) SEP=";" ;; esac   # Windows Git Bash
CP="build/classes$SEP$(ls lib/*.jar | tr '\n' "$SEP")"
rm -rf build/test-classes
mkdir -p build/test-classes
find tests -name "*.java" | sed 's/.*/"&"/' > build/test-sources.txt
javac -encoding UTF-8 -d build/test-classes -cp "$CP" @build/test-sources.txt
java -cp "build/test-classes$SEP$CP" creditflow.RunAllTests
