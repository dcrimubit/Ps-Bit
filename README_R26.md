# PS Touch Modern R26 — Byte-budget bitmap cache

Adds a generic byte-bounded LRU cache with tests, replacing the 4-entry bitmap cache in Compose with a 32 MiB allocation-byte budget. Oversize bitmaps render but are not retained. Eviction does not recycle bitmaps that may still be used by the draw frame.

Limitations: this only bounds the preview bitmap cache, **not** pixel layers, stroke snapshots, history, or decoding allocations. The project has not been compiled into an Android APK or device-tested. Android target SDK remains 35 until build compatibility is verified.
