# PS Touch Modern R29

Changes compared with R28:
- Removed the per-pixel `MutableSet<Int>` dirty tracking allocation from PixelLayer. Lazy tile capture now uses only the existing pre-write callback in UnifiedEditorHistory.
- Removed unused begin/end dirty tracking calls from unified stroke lifecycle.
- Marked PixelStrokeHistory as deprecated because it still uses full-layer snapshots; it remains for compatibility with earlier tests and is NOT removed.
- Added StrokeTrackingR29Test covering sparse painting, undo, redo, cancel, and empty strokes.

Verification: Kotlin core and test sources compiled; five targeted JVM test mains executed and passed. Android APK build NOT performed (SDK/Gradle unavailable). No runtime Android compatibility claims.
