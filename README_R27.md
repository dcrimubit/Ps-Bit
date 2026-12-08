# PS Touch Modern R27 — Dirty tile tracking

This revision adds dirty-pixel tracking during painting and checks only touched tiles when committing a stroke. It avoids a full-image **after** copy and a full-image tile scan. A full-image **before** snapshot is still allocated at stroke start and for cancellation. This is a partial memory optimization, not a complete memory-safe brush architecture.

Run `sh scripts/check_project.sh` and the standalone JVM tests. Android APK build remains unverified.
