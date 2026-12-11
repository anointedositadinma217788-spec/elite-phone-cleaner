# Elite Cleaner v0.1.0
Native Android maintenance utility, Kotlin and Compose. No ads, trackers, root or accessibility automation.

Build: GitHub Actions or JDK 17, Gradle 8.9, Android SDK 35; run `gradle testDebugUnitTest assembleDebug lintDebug`.

Cache removal uses Android's system confirmation; app data is not cleared. Junk files require explicit review. Battery saver opens Android settings. Thermal status is not CPU temperature. WorkManager reminders are periodic and may be deferred. Duplicate detection pending. See CHANGELOG.md. Full Android 14 device tests required before production release.
