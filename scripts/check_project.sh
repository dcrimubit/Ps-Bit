#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
echo '[1/4] Checking required project files'
for file in settings.gradle.kts build.gradle.kts app/build.gradle.kts core/build.gradle.kts app/src/main/AndroidManifest.xml; do test -s "$file" || { echo "Missing: $file"; exit 1; }; done
echo '[2/4] Compiling standalone Kotlin core'
mkdir -p build/audit
kotlinc core/src/main/kotlin/org/pstouch/core/*.kt -d build/audit/core.jar
echo '[3/4] Compiling Kotlin JVM test sources'
kotlinc -classpath build/audit/core.jar core/src/test/kotlin/org/pstouch/core/*.kt -d build/audit/tests.jar
echo '[4/4] Checking Android build prerequisites'
if command -v gradle >/dev/null 2>&1 && { test -n "${ANDROID_HOME:-}" || test -n "${ANDROID_SDK_ROOT:-}"; }; then
 echo 'Android prerequisites detected; run gradle :app:assembleDebug'
else
 echo 'BLOCKED: Android Gradle and/or Android SDK unavailable; no APK verification performed'
fi
