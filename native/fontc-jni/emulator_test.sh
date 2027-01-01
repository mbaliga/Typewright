#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
# Runs FontcDeviceTest and SaveOnLeavingDeviceTest on the emulator or phone adb sees (.github/workflows/fontc.yml), and says what the device said.
# Gradle only names a failing device test, so on a failure this prints its stack trace and any crash, and still fails.
set -uo pipefail
cd "$(dirname "$0")/../.."

echo "page size: $(adb shell getconf PAGE_SIZE)"
adb logcat -c || true
./gradlew :app-android:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.asoc.candlepunch.app.android.FontcDeviceTest,com.asoc.candlepunch.app.android.SaveOnLeavingDeviceTest
status=$?

adb logcat -d -s FontcDeviceTest:I
if [ "$status" -ne 0 ]; then
  echo "=== what the test said"
  find app-android/build/outputs/androidTest-results -name '*.xml' -exec cat {} +
  echo "=== crashes, and anything the system stopped"
  adb logcat -d -b crash
  adb logcat -d | grep -iE "TestRunner|lowmemorykiller|lmkd|am_kill|ActivityManager.*(kill|ANR|died)|com.asoc.candlepunch" | tail -200
fi
exit "$status"
