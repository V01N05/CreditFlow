#!/usr/bin/env bash
# Builds ready-to-share copies of CreditFlow in dist/:
#   dist/CreditFlow.jar + data/ + models/   runs anywhere Java 11+ is installed (double-click the jar)
#   dist/CreditFlow-<os>.zip                self-contained app with Java built in (needs JDK 17+ to build)
set -e
cd "$(dirname "$0")"
./build.sh

rm -rf dist
mkdir -p dist/CreditFlow/data dist/CreditFlow/models
printf 'Main-Class: creditflow.Main\n' > build/manifest.txt
jar cfm dist/CreditFlow/CreditFlow.jar build/manifest.txt -C build/classes .
cp data/Credit_Card_Only_2025.csv dist/CreditFlow/data/
cp models/creditflow_model.txt.gz dist/CreditFlow/models/
echo "Built dist/CreditFlow/CreditFlow.jar"

if ! command -v jpackage >/dev/null 2>&1; then
  echo "jpackage not found (needs JDK 17+): skipping the self-contained app."
  exit 0
fi

case "$(uname -s)" in
  Darwin) OS=mac ;;
  Linux)  OS=linux ;;
  *)      OS=windows ;;
esac

EXTRA=()
if [ "$OS" = windows ]; then
  # Second launcher that keeps a console window open, for troubleshooting.
  printf 'win-console=true\n' > build/console-launcher.properties
  EXTRA=(--add-launcher "CreditFlow-console=build/console-launcher.properties"
         --java-options "-Dsun.java2d.d3d=false")
fi

jpackage --type app-image --name CreditFlow --app-version 1.0 \
  --input dist/CreditFlow --main-jar CreditFlow.jar --main-class creditflow.Main \
  --add-modules java.desktop,java.logging,java.prefs "${EXTRA[@]}" --dest dist/app

if [ "$OS" = mac ]; then
  (cd dist/app && ditto -c -k --keepParent CreditFlow.app "../CreditFlow-$OS.zip")
elif [ "$OS" = windows ]; then
  powershell -NoProfile -Command "Compress-Archive -Path dist/app/CreditFlow -DestinationPath dist/CreditFlow-windows.zip -Force"
else
  (cd dist/app && zip -qr "../CreditFlow-$OS.zip" CreditFlow)
fi
echo "Built dist/CreditFlow-$OS.zip (unzip and open CreditFlow - no Java needed)"
