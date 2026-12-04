# Pyo for Android

The Android app for [Pyo](https://pyo.dev). Kotlin and Jetpack Compose.

## Requirements

- JDK 17
- Android SDK with platform 37.1 and Build Tools 36.0.0
- Gradle 9.9.2, only once, to create the wrapper (see below)

## Build

The repo doesn't have the Gradle wrapper yet. CI creates it from the pinned
Gradle on each build. To build locally, create it once with Gradle 9.9.2:

```sh
gradle wrapper --gradle-version 9.9.2 \
  --gradle-distribution-sha256-sum 971fcd7150ca4ba04852c0b2ca0d2d0ab9468e14b03473eab19528809914c76b
```

Then:

```sh
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug       # install on a connected phone or emulator
```

## CI

`.github/workflows/build.yml` builds the debug app on every push and pull
request. Download it from the run's `pyo-debug-apk` artifact.

## API spec

`api/pyo.json` is a copy of Pyo's OpenAPI spec from
`pyo-docs/openapi/pyo.json` (Pyo 0.53.0). The API client is generated from it.
Refresh it after each Pyo release.

## License

Apache-2.0, like Pyo.
