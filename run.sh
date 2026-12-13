#!/usr/bin/env bash
# Opens the CreditFlow desktop app. Pass --train to retrain, --evaluate to print metrics.
set -e
cd "$(dirname "$0")"
[ -d build/classes/creditflow ] || ./build.sh
java -cp build/classes creditflow.Main "$@"
