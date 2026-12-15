# Development status

Built by Victorious. Status words: **Requested**, **Proposed**, **Implemented**, **Built**, **Tested**, **Verified**, **Blocked**.
"Verified" means checked on a real device or against the real service. Nothing is production-ready yet.

| Feature | Implemented | Built | Tested | Verified | Notes |
| --- | --- | --- | --- | --- | --- |
| App skeleton, fleet dark neon theme, 12-section navigation | Yes | Yes (CI + local) | Unit tests only | No | UI never run on a device or emulator |
| fleet-fdroid sync: entry.jar signature + pinned signer | Yes | Yes | Unit tests with the real captured entry.jar | No | JVM only. Needs a check on a real Android device (JarFile verification on Android) |
| index-v2.json size + SHA-256 check against signed entry.json | Yes | Yes | Unit tests (match, size change, byte change) | No | |
| Rollback, future-timestamp and stale-index handling | Yes | Yes | Unit tests | No | Stale (over 30 days) is shown as a warning, not refused |
| HTTPS-only fetcher with size caps | Yes | Yes | Not tested | No | Redirects must stay on HTTPS |
| Offline cache (re-verified on every load) | Yes | Yes | Not tested | No | |
| App list and repository screens | Yes | Yes | Not tested | No | |
| Downloads, install, updates, security center, other sources | No | No | No | No | Planned |

## Known limits

- Only the fleet-fdroid repo is supported, and its pin is built in. Adding other repos is planned.
- Only index-v2 is read (the repo serves it). index-v1 is not used: its jar uses SHA-1 digests.
- APK downloads, APK hash checks, and signer-continuity checks are not built yet. The catalog already carries the APK SHA-256 and the app signer from the signed index.
- The index carries no summary, description, license or screenshots for the fleet apps today (license shows "Unknown" upstream).
- The launcher icon is a placeholder, not the brand logo.
- No license file is chosen yet (needs Don).
- Some fleet APKs are big (DroidCommand AI is about 404 MB). Download handling must account for that.
