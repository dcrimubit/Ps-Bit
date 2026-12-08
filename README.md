# PS Touch Modern R22 — Android document I/O integration

Based on R21. Adds Storage Access Framework Save/Open `.pstmx` and PNG export launchers to the Compose UI. Project serialization and PNG encoding run on background dispatchers. Open replaces the document and pixel layers and resets history; Save copies a validated temporary project into the chosen document URI. Uses Android system file pickers (no broad storage permission). Fixes a compile-time error in `ProjectStorage.save` (`forEachIndexed`).

## Known limitations
- No Android SDK/Gradle build or device validation in this environment; do not claim Android build PASS.
- Android SAF document providers do not guarantee atomic replacement of an existing URI; internal temporary file is atomic, external copy is not.
- Full-resolution snapshots and flattening use significant memory; large images can OOM.
- Export uses the core compositor; preview Android Canvas may differ for Overlay.
- Project files do not preserve undo history, transforms or masks; no Adobe project compatibility.
- Imported images are still scaled to document dimensions.

## Verification
Compile Kotlin core using `kotlinc core/src/main/kotlin/org/pstouch/core/*.kt -d /tmp/pstouch-r22-core.jar` and run JVM tests independently. Android build requires Android Studio/SDK/Gradle.

## R23 build readiness
Run `./scripts/check_project.sh` to compile the standalone Kotlin core and test sources and check Android build prerequisites. This does not produce an APK without Gradle and Android SDK. See the accompanying R23 audit report.
