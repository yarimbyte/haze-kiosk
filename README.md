# 🔒 haze-kiosk

[🇹🇷 Türkçe](docs/README.tr.md)

Locks an Android tablet or phone to your own home screen and the few apps you choose.

Your app becomes the home screen that cannot be left. The browser, the camera and the apps on your list open; nothing
else does. The lock comes back by itself after a restart.

[![The orb of the locked tablet opens into Haze, a hologram that speaks](docs/images/haze-speaking.webp)](docs/your-own.md)

This is how far it can go: Haze, our own assistant, on a tablet locked with this library. A hologram like this
[can be made from your own video](docs/hologram.md); Haze's own face and voice are not in the library.

This is what you get today, the ready-made sample:

![The sample home screen thinks and then says the time](docs/images/face.webp)

| Thinking | Speaking | Upright |
|---|---|---|
| ![Thinking](docs/images/thinking.webp) | ![Speaking](docs/images/speaking.webp) | ![Upright](docs/images/upright.webp) |

The sample is in Turkish here; it follows the language of the device. The face is drawn by code and is
nobody's likeness.

## Is it for you?

- You have a tablet or phone on a wall, a desk or in a shop that should do only a few things
- You want to switch the lock from a computer, without a management service or an account
- You can reset the device once: Android gives this right only to a device without accounts

## Set it up

**[Step by step guide](docs/setup.md)**: which devices work, what to turn on in the settings, how to lock, how to get out and
how to remove everything. It uses a ready-made sample app, so no code is needed.

## In your own app

Android 9 or newer; the app may support Android 8, where the lock stays off. In `settings.gradle`, add the `ivy` part:

```groovy
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        ivy {
            url = uri("https://github.com/yarimbyte/haze-kiosk/releases/download")
            patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeModule("io.github.yarimbyte", "haze-kiosk") }
        }
    }
}
```

In your app's `build.gradle` (both files read the same in Kotlin, as `.gradle.kts`):

```groovy
dependencies {
    implementation("io.github.yarimbyte:haze-kiosk:0.3.1@aar")
}
```

In `AndroidManifest.xml`, offer one screen of your app as the home screen:

```xml
<activity
    android:name=".HomeActivity"
    android:exported="true"
    android:launchMode="singleTask">
    <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.HOME" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent-filter>
</activity>
```

Start the lock whenever that screen comes to the front:

```java
@Override
protected void onResume() {
    super.onResume();
    Kiosk.enter(this);
}
```

Say what else opens, in `res/values/kiosk.xml`. This one lets the settings in:

```xml
<resources>
    <string-array name="kiosk_allowed" translatable="false">
        <item>com.android.settings</item>
    </string-array>
</resources>
```

The face of the sample is a view of the library. Your app tells it what it is doing (`IDLE`, `LISTENING`, `THINKING` or
`SPEAKING`) and, if it knows, how loud the voice is with `setLevel`:

```xml
<io.github.yarimbyte.kiosk.FaceView
    android:id="@+id/face"
    android:layout_width="match_parent"
    android:layout_height="match_parent" />
```

```java
face.setState(FaceView.State.THINKING);
```

The same view can show a hologram of a real face instead: **[A hologram that speaks](docs/hologram.md)** shows how to make one
from your own video, how to give it a voice, and how it smiles.

Then follow the [guide](docs/setup.md) with your own app's file and name. [sample](sample) is the smallest app with all of
this in it.

**[From the sample to your own](docs/your-own.md)** shows how far it can go, with pictures of Haze, our own assistant on this
library, and how to get there: your picture, your assistant, your voice.

## Commands

For an app named `com.example.wall`:

```sh
adb shell am broadcast -n com.example.wall/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.ON
```

The same command with another ending. Each answers with the state of the lock.

| Ending | What it does |
|---|---|
| `ON` | Locks. `--es allow "com.example.one,com.example.two"` lets more apps in |
| `OFF` | Unlocks; the app stays the device owner |
| `STATUS` | Changes nothing |
| `RELEASE` | Unlocks and gives the device back; the app can be uninstalled again |

`Kiosk.turnOn`, `turnOff` and `release` do the same from your own code.

## Settings

| Resource | Default | Meaning |
|---|---|---|
| `kiosk_allowed` | empty | Package names that open besides your app |
| `kiosk_browser` | `true` | The default browser opens |
| `kiosk_camera` | `true` | The default camera opens |
| `kiosk_lock_screen` | `true` | Whether Android's own lock screen shows; with `false` the home screen comes up at once. A device with a PIN keeps it |
| `kiosk_vpn` | empty | A VPN app that opens and that Android connects after a restart |

## Good to know

- **There is no way out on the tablet.** Keep a computer whose cable the tablet trusts, and choose "Always allow" in
  Android's question. The question opens under the lock too.
- **Letting the settings in loosens the lock.** Whoever holds the tablet can then change the network or reset it.
- **Notifications and recent apps are hidden** while the lock is on. The Home button and the power menu stay.
- **Safe mode starts without your app**, so also without the lock.
- **The hologram's mouth needs Android 13.** Before that it moves and blinks with its mouth shut.
- **The mouth opens only a little when it knows just how loud the voice is**, as with Android's own voice. Give it the
  [letters and their times](docs/hologram.md#let-it-speak) as well, and it takes their shape.
- **Making a hologram has not been tried with a filmed person yet**, only with computer-made clips. If yours gives you trouble,
  open an issue.
- **It opens no network connection** and collects nothing.

Tried on a Galaxy Tab S9 FE+ with Android 16. Other devices have not been tried.

## Taking part

[CONTRIBUTING.md](CONTRIBUTING.md) explains how a change gets in, [SECURITY.md](SECURITY.md) how to report a security
problem, and [CHANGELOG.md](CHANGELOG.md) what changed. Licensed under the [Apache License 2.0](LICENSE).

More projects and videos: [yarimbyte](https://github.com/yarimbyte) · [YouTube](https://www.youtube.com/@yarimbyte) · [Instagram](https://www.instagram.com/yarimbyte)
