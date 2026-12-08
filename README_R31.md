# PS Touch Modern R31 — Android APK CI build

This release adds a GitHub Actions workflow to compile an Android debug APK. It does **not** include a prebuilt APK, and no Android build has yet succeeded in this environment.

## Build via GitHub
1. Create a private GitHub repository. Upload the *contents* of this directory to its root.
2. Open Actions > Android debug APK > Run workflow.
3. If the build passes, open the run > Artifacts > PSTouchModern-R31-debug-apk.
4. Extract the artifact and install app-debug.apk on your Android phone.
5. If the build fails, send the complete failing Gradle error log for code fixes.

Android SDK 35, JDK 17, Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21.
The project is an unfinished prototype, not a feature-complete PS Touch replacement.
