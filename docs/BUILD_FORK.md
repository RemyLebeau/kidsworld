# Building the adult-mode fork

## Requirements

- JDK 17.
- Android SDK platform 34 and build-tools 34.0.0, with SDK licences accepted.
- The checked-in Gradle 8.9 wrapper; network access for the first dependency download.

Check out `adult-mode`, or the `v1.1.0-adult.7` tag for this release. Set `JAVA_HOME` to JDK 17 and `ANDROID_HOME` to your SDK (or configure the SDK locally in an untracked `local.properties`).

```sh
./gradlew --no-daemon assembleRelease
```

On Windows, use `gradlew.bat`. The APK is written to `app/build/outputs/apk/release/app-release.apk`.
After the dependencies are cached, `--offline` can be added. No machine-specific SDK paths are committed.

## Signing and versioning

The existing release build configuration signs with the local Android debug signing configuration. The published personal-trial APK was built with the owner's retained local key. **The private key is not in this repository.** A fresh checkout generally generates/uses a different local debug key, so its APK cannot replace the published APK while retaining data unless it is signed with the same original key.

This fork keeps application ID `io.github.dariusquack.kidsworld` and versionCode `3` across adult-mode trial builds, allowing same-key APK replacement/rollback. The release versionName is `1.1.0-adult.7`. This is not a Play Store versioning strategy. Do not uninstall or clear app data to work around a signing mismatch unless losing the PIN, profiles, tasks and usage is intended.

The intended future shared distribution should have its own maintained release signing setup. Never commit a keystore, signing password, service token or device backup.

## Checks and validation status

Assembly runs the configured release lint checks. Existing optional unit tests can be run with:

```sh
./gradlew testDebugUnitTest
```

They were not run for this personal adult.7 release. See [release notes](releases/v1.1.0-adult.7.md) for the precise validation scope and remaining device checks.
