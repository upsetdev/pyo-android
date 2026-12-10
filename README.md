# Pyo for Android

The Android app for [Pyo](https://pyo.dev). Kotlin and Jetpack Compose.

## Requirements

- JDK 17
- Android SDK with platform 37.1 and Build Tools 36.0.0
- For a release bundle: NDK 27.3.13750724. It reads the symbols out of the
  native libraries AndroidX brings. No native code is built.

## What the app does

- Sign in to Pyo Cloud or a self-hosted Pyo with its URL. The app shows a
  code. You enter it on your Pyo's sign-in page in the browser, and the app
  is signed in. Keys are stored encrypted with the Android Keystore. Several
  accounts can be signed in.
- Home: the team's status, deploys today, the last 24 hours of traffic as
  visitors, requests, errors and p95, anything that needs attention, and the
  projects as cards or a list.
- Projects and services: deploy, restart, stop, scale, logs, deployment
  pages, rollback. Rollback asks for the phone's fingerprint, face or screen
  lock. Without a screen lock, rollback is refused.
- Service pages: environment variables (secrets revealed on request),
  domains, volumes, scaling, cron jobs, firewall rules, the web firewall, and
  project settings.
- Databases and storage: Postgres, MySQL and KV databases, backups and
  restore, extensions, logs, analytics, team backups, volumes, images and the
  registry.
- Clusters and servers, under More: clusters, servers, placement,
  maintenance, removal, and a join command for a new server.
- Members and teams: invite, change roles, remove, create and rename teams.
- Failed deploys: a background check runs about every 15 minutes and posts a
  notification for each new failure. Tapping it opens the deployment.
- Vercel, read only: projects and recent deployments. The token is stored on
  the phone and sent to Vercel.
- Move to Pyo: imports Vercel projects into Pyo. After you confirm, the app
  sends the Vercel token to your Pyo for that import. Pyo keeps it in memory
  and doesn't store it. Owners and admins only.

Limits:

- Failed-deploy notices are checked in the background, not pushed. They can
  arrive up to about 15 minutes late, and not at all while the phone has no
  network or the OS stops background work.
- Services can't be created from the app yet, and environment variables and
  domains can't be added or edited. Use the dashboard for those.

## Build

The Gradle wrapper downloads Gradle 9.9.2 and checks its checksum.

```sh
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug       # install on a connected phone or emulator
```

## Release

Google Play takes an app bundle signed with the upload key. Put the key file
and a `keystore.properties` in the repo root. Git ignores both.

```properties
storeFile=upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

Raise `versionCode` in `app/build.gradle.kts` for every upload. Then:

```sh
./gradlew bundleRelease      # app/build/outputs/bundle/release/app-release.aab
```

Upload the bundle to the internal testing track first.

Without `keystore.properties`, `assembleRelease` signs with the debug key for
testing, and `bundleRelease` stops with an error.

## CI

`.github/workflows/build.yml` builds the debug app on every push and pull
request. Download it from the run's `pyo-debug-apk` artifact.

A manual run (`gh workflow run build.yml --ref <branch>`) also builds the
signed bundle, after the tests and the launch check pass. Download it from the
run's `pyo-release-aab` artifact. It needs two repo secrets:

- `UPLOAD_KEYSTORE`: the upload key file, base64 encoded
- `UPLOAD_KEY_PASSWORD`: its password. The key alias is `upload`.

## API spec

`api/pyo.json` is a copy of Pyo's OpenAPI spec from
`pyo-docs/openapi/pyo.json` (Pyo 0.53.0). The API client is generated from it.
Refresh it after each Pyo release.

## License

Apache-2.0.
