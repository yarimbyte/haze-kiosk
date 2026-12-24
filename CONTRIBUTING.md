# Contributing

## How a change gets in

1. Open an issue first, unless the change is small. A security problem goes through [SECURITY.md](SECURITY.md).
2. Branch from `develop`: `feature/<name>`, `fix/<name>` or `chore/<name>`.
3. Open a pull request against `develop`. It is merged as one commit when the tests pass on every system.

`main` is what people install, so it only takes `develop`, at a release. Nobody pushes to either branch directly.

A release: a pull request to `develop` sets `VERSION`, the version in the install command of both READMEs, and turns
"Unreleased" in `CHANGELOG.md` into that version. Then a pull request takes `develop` into `main` with a merge commit.
The tag `v<version>` and the GitHub release are made from that commit automatically.

## Rules

- Java and the Android SDK only, no other dependency. The lock works from Android 9; the library loads from Android 8.
- The library locks a device and shows the face on it. A change that opens a network connection or collects something does not fit.
- Every change in behaviour that a computer can check comes with a test: `./gradlew :haze-kiosk:testDebugUnitTest`. Say in
  the pull request on which device you tried the lock itself.
- No real person's face or voice goes into the repository.
- Use fictional names, addresses and values in tests and examples.
- `README.md` has a Turkish version in `docs/`; change both languages together.
- Contributions are accepted under the Apache License 2.0, as in `LICENSE`.
