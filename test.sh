#!/bin/bash
# Tests für die reine Erkennungslogik (läuft auf dem normalen JVM, ohne Gerät).
set -euo pipefail
P=$(cd "$(dirname "$0")" && pwd)
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
JAR=$(ls "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)
[ -z "$JAR" ] && JAR=$(ls "$SDK"/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)
[ -n "$JAR" ] || { echo "android.jar not found under $SDK" >&2; exit 1; }

OUT=$P/build/test
rm -rf "$OUT" && mkdir -p "$OUT"
javac -classpath "$JAR" -d "$OUT" \
  "$P/java/com/buddyapps/netzmonitor/SmsRules.java" \
  "$P/java/com/buddyapps/netzmonitor/SendBudget.java" \
  "$P/java/com/buddyapps/netzmonitor/UpdateLogic.java" \
  "$P/test/SmsFrom80112Test.java" \
  "$P/test/SendBudgetTest.java" \
  "$P/test/UpdaterTest.java"
java -classpath "$OUT:$JAR" com.buddyapps.netzmonitor.SmsFrom80112Test
java -classpath "$OUT:$JAR" com.buddyapps.netzmonitor.SendBudgetTest
java -classpath "$OUT:$JAR" com.buddyapps.netzmonitor.UpdaterTest
