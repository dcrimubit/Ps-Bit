#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p build/audit
kotlinc core/src/main/kotlin/org/pstouch/core/*.kt -d build/audit/core.jar
kotlinc -classpath build/audit/core.jar core/src/test/kotlin/org/pstouch/core/*.kt -d build/audit/tests.jar
for test in PixelEngineTest ImportPaintTest LayerCommandsTest ProjectStorageTest UnifiedHistoryTest DirtyTileTrackingTest LazyTileSnapshotTest StrokeTrackingR29Test; do
  echo "RUN $test"
  kotlin -classpath build/audit/core.jar:build/audit/tests.jar org.pstouch.core.${test}Kt
done
for test in ImageImportPolicyTest ByteBudgetCacheTest StorageSafetyTest; do
  echo "RUN $test"
  kotlin -classpath build/audit/core.jar:build/audit/tests.jar org.pstouch.core.${test}
done
if command -v gradle >/dev/null 2>&1 && { test -n "${ANDROID_HOME:-}" || test -n "${ANDROID_SDK_ROOT:-}"; }; then
 gradle :app:assembleDebug
else
 echo 'ANDROID_BUILD_BLOCKED: Android SDK and/or Gradle not installed'
fi
