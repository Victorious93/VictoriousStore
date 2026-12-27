<p align="center">
  <img src="docs/assets/logo.png" alt="Victorious Store: glass app grid with a V tile" width="360">
</p>

<h1 align="center">Victorious Store</h1>

<p align="center"><b>A privacy-first, standalone Android app store for the Victorious Framework fleet.</b></p>

<p align="center">
  <img alt="Status: early development" src="https://img.shields.io/badge/status-early%20development-FF2BD6?style=flat-square&labelColor=0B0F1A">
  <img alt="Platform: Android" src="https://img.shields.io/badge/platform-Android-00E5FF?style=flat-square&labelColor=0B0F1A">
  <a href="https://victorious-framework.pages.dev"><img alt="Victorious Framework" src="https://img.shields.io/badge/Victorious-Framework-FF2BD6?style=flat-square&labelColor=0B0F1A"></a>
</p>

> **Status: debug preview.** CI builds an Android APK that can sync the signed Fleet
> catalog and download APKs with size and checksum checks. Live device testing is still
> pending. There is no public release, app installation, or update support yet.

## Offline extension examples

Open **Fleet applications** without syncing a repository. Search for VictorRoot, VictorFiles or
VictorSuite, inspect requests and exact dependencies, and save each example with
the Android document picker. Store compares each saved file byte for byte with
the reviewed asset. Use a local destination for offline use.

For VictorRoot Review, save both `health.vext` and `review.vflow` and select
them together in a compatible host. These unsigned examples demonstrate the
format. A digest does not establish publisher identity. Store never executes
packages or grants their requests.

The five examples and Kotlin validator come from
[VictorExtensions at 200929f](https://github.com/Victorious93/victorious-fleet/tree/200929f1ce9b6a08691ab892005e4f73fe5b3115/victor-extensions).
Update them together and run `./gradlew testDebugUnitTest lintDebug assembleDebug`.

## What it is

Victorious Store is meant to find, download, verify, install and update Android apps. It
takes the practical best of [F-Droid](https://f-droid.org), [Obtainium](https://github.com/ImranR98/Obtainium)
and [Aurora Store](https://gitlab.com/AuroraOSS/AuroraStore), and has its own identity and
code. It is not a fork of any of them.

- **Standalone.** It needs no account, no Google services and no other fleet app.
  Fleet integrations are optional add-ons.
- **Primary source:** the fleet's own F-Droid repository,
  [Victorious93/fleet-fdroid](https://github.com/Victorious93/fleet-fdroid)
  (`https://victorious93.github.io/fleet-fdroid/repo`).
- **Verify first.** If a signature, hash or signing certificate does not check out, the
  install is refused. There is no "install anyway" fallback that skips verification.

## Features

Status key: **Available** = built, tested and verified. **In progress** = work has started
but it is not usable yet. **Planned** = not started.

| Area | What it will do | Status |
| --- | --- | --- |
| App skeleton and fleet dark neon theme | Kotlin + Jetpack Compose + Material 3, dark by default | In progress |
| Debug APK build in CI | GitHub Actions builds an installable debug APK | In progress |
| fleet-fdroid catalog sync | Fetch the signed F-Droid index, verify it, show the app list | In progress (code and unit tests exist; not yet checked on a device) |
| Repository signature and fingerprint checks | Pinned signer, signed index checks, freshness checks | In progress (fleet-fdroid only) |
| App detail pages | Version, size, SHA-256, permissions, signing info, release notes | Planned |
| Download manager | HTTPS-only, size and SHA-256 check, resume, cancel, Wi-Fi only, mobile data warning over 100 MB. Queue, retry policy and background downloads still to do | In progress (code and unit tests exist; not checked on a device) |
| Standard install | Android PackageInstaller, user-confirmed, certificate continuity | Planned |
| Update engine | Manual and scheduled checks, channels, pinning, ignore a version | Planned |
| More sources | Other F-Droid repos, GitHub and GitLab releases, direct APK URLs | Planned |
| Offline use | Cached catalogs, local APKs, local and LAN repos, bundle export | Planned |
| Security center | Permissions, signer changes, tracker signatures, audit log | Planned |
| Optional Shizuku and root install | Only with explicit, user-controlled authorization | Planned |
| Release channels | Stable, beta, nightly, development | Planned |
| Bundle profiles | Install a set of fleet apps in one go | Planned |
| Fleet integrations | droidcommand-AI, VictorLinux, VictorSuite, VictorFiles, and others | Planned |
| Multi-device management | Opt-in pairing and deployment for your own devices | Planned |
| Self-hostable publishing tools | Index generation, staging, promotion, withdrawal | Planned |
| Backup and migration | Inventory, repo config and favorites export | Planned |

## Privacy

These are design rules for the app. They are goals until the code exists and is verified.

- No account needed. No Google account. No ads. No analytics SDKs.
- No telemetry on by default. Recommendations are made on the device, without tracking.
- HTTPS only. Repository metadata is checked for signatures and freshness.
- Credentials are kept in the Android Keystore.
- Any outside malware scan is optional and asks for your consent before anything is uploaded.
- A valid signature proves integrity. It does not prove an app is safe. The app will say so.
- No fake ratings, reviews, download counts or security scores.

## Build

Needs JDK 17 and the Android SDK (platform 35). Then:

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`. CI runs the same steps and uploads the
APK and its SHA-256 as a build artifact. It is a debug-signed build, not a release.
See [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md) for exactly what is built, tested and verified.

## How the fleet repository is checked

1. Download `entry.jar` over HTTPS.
2. Check its jar signature, and that the signing certificate SHA-256 equals the pinned
   fingerprint `C4:36:CD:94:36:9B:A5:0B:04:1F:88:59:17:52:D2:28:D1:F7:08:3E:0A:C8:A1:38:E1:F8:06:BF:28:98:FF:7A`.
3. Read the signed `entry.json`, download `index-v2.json`, and check its size and SHA-256 against it.
4. Refuse an index older than the last one accepted, or from the future.

If any step fails, the repository data is refused. There is no skip-the-check fallback.

## Roadmap

1. **Audit.** Read the fleet repos and the fleet-fdroid index. *(in progress)*
2. **Core catalog.** App skeleton, theme, CI, signed fleet-fdroid index sync.
3. **Downloads and standard install.**
4. **Updates and installed-app tracking.**
5. **Repository security and app verification.**
6. **More sources and offline use.**
7. **Optional Shizuku and root install.**
8. **Fleet integrations.**
9. **Multi-device management.**
10. **Publishing tools.**
11. **Polish, accessibility, performance.**
12. **Security testing, docs and release engineering.**

A reliable core store comes before advanced features.

## Credits

Built by **Victorious** for the [Victorious Framework](https://victorious-framework.pages.dev)
fleet. Thanks to the F-Droid, Obtainium and Aurora Store projects for the ideas this
project learns from.

Third-party libraries:

- [Lottie for Android](https://github.com/airbnb/lottie-android) (lottie-compose), Apache-2.0.
  Used for the small neon loading, empty-list and download-complete animations. The
  animation files are made by Victorious and bundled in the app.

License: not chosen yet. It will be added in a separate change.

## Security checks

`.github/workflows/security-scan.yml` scans for committed secrets (gitleaks, full git history) and known-vulnerable dependencies (osv-scanner, plus direct Gradle dependencies) on every pull request, on pushes to `main` and weekly. It is report-only: findings show as warnings and in the run summary, with secret values redacted, and never block a merge.
