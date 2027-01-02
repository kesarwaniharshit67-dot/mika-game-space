# Security Policy

## Supported Versions

Security fixes are applied to the latest published release on `main`:

| Version | Supported |
| --- | --- |
| `v3.7.x` (latest) | Yes |
| `< v3.7.0` | No — please upgrade to the latest release |

## What Counts as a Security Issue

Examples include:
- Exposure or improper handling of user-supplied AI/TTS API keys (`MikaKeystore` / `CrashReportStore` redaction)
- Unintended data leakage over the network, inside WebView JavaScript, or in `MikaNetGuardService`
- Unsafe exported Android components, `Intent` hijacking, or overlay/permission bypass bugs
- Arbitrary script execution inside the local 3D avatar `WebView` (`mika_3d_overlay.html`)

## How to Report a Vulnerability

Please do **not** open a public GitHub issue with exploit details, real API keys, or personal data.

1. Use GitHub's **Security → Report a vulnerability** (Private Vulnerability Reporting) if enabled on the repository.
2. If private reporting is unavailable, open a minimal public issue titled `Security contact request` **without** exploit details or secrets so the maintainer can arrange a private follow-up.

Please include:
- Affected version (`v3.x.x`) and Android version / device model
- Clear reproduction steps (with any secrets/keys redacted)
- Expected vs. actual impact

## Response Expectations

Mika Game Space is maintained by an independent developer in free time, so responses are best-effort. Valid reports will be reviewed, fixed in the public repo, and credited in release notes if desired.
