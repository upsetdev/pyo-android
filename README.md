# Pyo for Android

The Android app for [Pyo](https://pyo.dev). Kotlin and Jetpack Compose.

## Requirements

- JDK 17
- Android SDK with platform 37.1 and Build Tools 36.0.0

## Build

The Gradle wrapper downloads Gradle 9.9.2 and checks its checksum.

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

Apache-2.0.
