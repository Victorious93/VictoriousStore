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
| APK download manager: HTTPS-only, from index URLs only, size + SHA-256 check, delete on mismatch | Yes | Yes | Unit tests (fake server) | No | Not run against the real server or on a device |
| Resume, cancel (deletes partial), progress, speed, ETA, free-space check | Yes | Yes | Unit tests for resume, restart, cancel cleanup, storage | No | Progress UI never seen on a device |
| Network policy: warn over 100 MB on mobile data, optional Wi-Fi-only setting | Yes | Yes | Unit tests for the decision logic | No | The ConnectivityManager reading (metered vs unmetered) is untested on a device |
| Install, updates, security center, other sources | No | No | No | No | Planned. Install belongs to directive Phase 3 but is deliberately left out of this step |

## Known limits

- Downloads only run while the app is open. Background downloads, notifications and WorkManager are not built.
- One APK version per app is offered: newest explicitly stable when present, otherwise newest listed. Missing channel metadata is shown as Unspecified. User-configurable channels are not built yet.
- A downloaded file is only saved and checked. Nothing installs it, and the app signer is not checked against the signed APK yet (that needs the install step).

- Only the fleet-fdroid repo is supported, and its pin is built in. Adding other repos is planned.
- Only index-v2 is read (the repo serves it). index-v1 is not used: its jar uses SHA-1 digests.
- Foreground downloads enforce the listed file size and APK SHA-256. The catalog carries the app signer, but APK signer continuity, installation, and updates are not built yet.
- The index carries no summary, description, license or screenshots for the fleet apps today (license shows "Unknown" upstream).
- The launcher icon is a placeholder, not the brand logo.
- No license file is chosen yet (needs the owner).
- Some fleet APKs are big (DroidCommand AI is about 404 MB). Download handling must account for that.
