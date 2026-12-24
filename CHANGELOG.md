# Changelog

Versions follow semantic versioning. The version is in `VERSION` and in the git tag (`v0.1.0`).

## Unreleased

- The pages put the download address in `settings.gradle`; a new Android Studio project refuses it in `build.gradle`.

## 0.3.1

- The line of the voice moves with the lips; it was a twentieth of a second behind them.
- The pages tell what to know before you make a hologram.

## 0.3.0

- A speaking hologram in `FaceView`: `setHologram`. It breathes, blinks and turns its head; its mouth follows the letters of the
  voice, or its loudness. The mouth needs Android 13.
- `VoicePlayer` plays a sentence and moves the mouth with what is heard.
- Expressions: `show("smile")`, and `think` in the state `THINKING`.
- `scripts/make-hologram.py` makes a hologram from one clip of a face. The sample keeps the face drawn by lines.

## 0.2.2

- Pages only: Haze comes first, the ready-made sample right below. The library is unchanged.

## 0.2.1

- Pages only: Haze speaking on the tablet, and what comes next. The library is unchanged.

## 0.2.0

- `kiosk_lock_screen`: the home screen can come up without Android's lock screen before it.

## 0.1.0

First version.

- Locks a device to the app's own home screen and the apps it lets in, also after a restart.
- Switched over the cable with `ON`, `OFF`, `STATUS` and `RELEASE`, or from the app.
- Can keep a VPN app connected after a restart.
- Android's "Allow USB debugging?" question opens under the lock.
- `FaceView`: a face drawn by code that listens, thinks and speaks with your app.
- A ready-made sample app to try the lock without writing code.
