#!/usr/bin/env bash
# Compiles CreditFlow (code/) into build/classes. Requires JDK 11+.
set -e
cd "$(dirname "$0")"
if ! command -v javac >/dev/null 2>&1; then
  echo "javac was not found. Install a JDK 11 or newer (e.g. https://adoptium.net) and try again."
  exit 1
fi
rm -rf build/classes
mkdir -p build/classes
find code -name "*.java" | sed 's/.*/"&"/' > build/sources.txt
javac -encoding UTF-8 -d build/classes @build/sources.txt || {
  echo "Compilation failed. CreditFlow needs JDK 11 or newer - check with: javac -version"
  exit 1
}
echo "Built -> build/classes"
