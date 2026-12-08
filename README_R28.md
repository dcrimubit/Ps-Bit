# PS Touch Modern R28

This iteration changes UnifiedEditorHistory stroke capture to lazy 64x64 tile snapshots. Before the first pixel mutation in a tile, the engine records its original pixels. End stroke stores only modified tile pairs; cancel restores captured tiles. The legacy PixelStrokeHistory still uses full-image snapshots and is not migrated.

Run `sh scripts/check_project.sh` for core compilation. Android SDK and Gradle are still required for an APK build.
