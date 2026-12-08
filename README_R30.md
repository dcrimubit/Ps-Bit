# PS Touch Modern R30 — Android build gate

This iteration adds `scripts/verify_r30.sh`, an executable repeatable JVM test suite and conditional Android debug build command. It also removes a redundant Compose pointerInput import.

Run `./scripts/verify_r30.sh` from the project directory. The script compiles core, compiles tests, runs 11 test entry points, and attempts `gradle :app:assembleDebug` only when Android SDK and Gradle are installed. This is NOT a verified Android build; there is no APK in this package.

To build on a development workstation: install Android Studio with Android SDK Platform 35 and Build Tools, Gradle compatible with AGP 8.7.3, and JDK 17. Run `gradle :app:assembleDebug` (or use Android Studio). Gradle wrapper is not included. Android device tests are still required.
