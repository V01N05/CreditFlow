#!/usr/bin/env bash
# Compiles CreditFlow (code/) into build/classes. Requires JDK 11+.
set -e
cd "$(dirname "$0")"
rm -rf build/classes
mkdir -p build/classes
javac -encoding UTF-8 -d build/classes $(find code -name "*.java")
echo "Built -> build/classes"
