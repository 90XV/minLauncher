# Contributing

Contributions are welcome, especially bug fixes and small improvements that keep the launcher fast, offline, and uncluttered.

## Local setup

- JDK 17
- Android SDK with platform 35 and build-tools 35.0.0

## Checks before opening a PR

Run the unit tests and lint checks:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Please keep dependencies minimal and avoid adding anything that requires network access or analytics permissions.
