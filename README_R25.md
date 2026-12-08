# PS Touch Modern R25 — Bounded Image Import

Changes: image import uses two-pass bounds decoding, power-of-two downsampling, off-main-thread decode and pixel extraction, validation of source and document dimensions, and error feedback. Imports are still resized to document dimensions; independent layer transforms are not implemented. The bitmap cache and full-image stroke snapshots remain memory risks.

Verification: standalone Kotlin core and import policy tests. Android APK build not verified (SDK/Gradle unavailable).
