# Security Policy

## Reporting a Vulnerability

If you find a security or privacy issue in **minLauncher**, please do not open a public issue with exploit details first.

Instead, report it privately via GitHub Security Advisories (**Security -> Advisories -> Report a vulnerability**) or email the maintainer listed in the git commit history. Include:

- Affected version or commit hash
- Steps to reproduce
- Potential impact (e.g., data exposure, intent spoofing, permission bypass)

## Security & Privacy Model

minLauncher is designed to stay strictly local on your device:

- **No network access**: The app does not request `android.permission.INTERNET` or `ACCESS_NETWORK_STATE`, and `usesCleartextTraffic` is explicitly `false`. No analytics, crash reporters, or telemetry SDKs are included.
- **No cloud backups**: `allowBackup` is `false`, and both `fullBackupContent` and `dataExtractionRules` exclude app files and DataStore preferences from cloud backup and device-to-device transfer so local reminders and launch counts do not leave the device.
- **Minimal permissions**:
  - `QUERY_ALL_PACKAGES`: Required on Android 11+ to list installed launchable apps.
  - `PACKAGE_USAGE_STATS` (optional): Only used if you grant Usage Access in Android Settings to auto-populate the 8 most-used apps.
  - `READ_CALENDAR` (optional): Only requested if you enable Android Calendar sync under Today's Reminders; read-only.
- **Protected broadcast receivers**: Dynamic receivers for time ticks and package updates use `Context.RECEIVER_NOT_EXPORTED` on Android 13+.
- **Release hardening**: Release builds enable R8 minification (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`).

## Supported Versions

Only the latest state on the default branch / latest release is supported with security updates.
