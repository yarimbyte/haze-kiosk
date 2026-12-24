# From the sample to your own

[🇹🇷 Türkçe](your-own.tr.md) · [Back to the README](../README.md)

The sample is the start. This is how far we have taken it: Haze, our own assistant, on the same library and the same tablet.

![Haze's home screen: a hologram in the rings, the clock, the buttons](images/haze.webp)

![Haze works on a question and shows its steps on the left](images/haze-answer.webp)

Locked, Haze is a glowing orb with the clock and the date. A touch opens the orb into Haze:

![The locked tablet: a glowing orb, the clock and the date](images/haze-locked.webp)

Haze's face, voice and assistant are not in this repository; the lock, the speaking hologram and the design of the sample are. This part needs a little
Android programming.

## What changed on the way

| In the sample | In Haze |
|---|---|
| A face drawn by code | A hologram made from our own video, in the same rings |
| The button tells the time | The button listens; the question goes to our assistant |
| The box shows two fixed steps | The box shows what the assistant thinks and which tools it uses, as it happens |
| Browser, camera, settings, apps | Our own panel, the browser, a keyboard for typing, the apps |
| Android's own lock screen | A glowing orb with the clock and the date |
| No notifications | A bell on the right opens them in a drawer |

## Do it step by step

### 1. Make it yours

Copy the [sample](../sample) folder and give it your own `applicationId` in `build.gradle`. In the [guide](setup.md)'s commands
your name then takes the place of `io.github.yarimbyte.kiosk.sample`.

### 2. Choose the apps

In `res/values/kiosk.xml`:

```xml
<string-array name="kiosk_allowed" translatable="false">
    <item>com.android.settings</item>
    <item>com.example.music</item>
</string-array>
```

The buttons are in `res/layout/home.xml`, what they open is in `HomeActivity.onCreate`.

### 3. Change the face

Keep the face of lines, or make [a hologram from your own video](hologram.md#make-one-from-your-own-video), put its folder into
the assets and call `face.setHologram("hologram")` in `HomeActivity`. Its lips need the sound
itself: in `say()` write the sentence with `synthesizeToFile` and [play it with `VoicePlayer`](hologram.md#let-it-speak) instead of
`speak`. Use a face you have the rights to.

### 4. Connect your assistant

In `HomeActivity`, `think()` is the place. Send the question to your own server or model there, and give the answer to `say()`:

```java
private void think(String question) {
    face.setState(FaceView.State.THINKING);
    assistant.ask(question, answer -> say(answer));   // your own code
}
```

Ask on another thread and answer on the main one. Keep the key of a paid service on your server, not in the app: anyone who has
the app can read it.

### 5. Let it listen

Android's `SpeechRecognizer` turns speech into words. Add the `RECORD_AUDIO` permission to the manifest and ask for it once.
The rings and the line follow your voice:

```java
speech.setRecognitionListener(new RecognitionListener() {
    @Override public void onReadyForSpeech(Bundle b) { face.setState(FaceView.State.LISTENING); }
    @Override public void onRmsChanged(float db) { face.setLevel(db / 10); }
    @Override public void onResults(Bundle b) {
        think(b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).get(0));
    }
    // ... the other methods may stay empty; onError sets the face back to IDLE
});
```

### 6. Show its steps

The box on the left is the text view `steps`. Each time your assistant begins something, add a line to it. When the text grows
long, put it in a `ScrollView`.

### 7. Your own lock screen

Two settings put your home screen in the place of Android's lock screen. In `res/values/kiosk.xml`:

```xml
<bool name="kiosk_lock_screen">false</bool>
```

In `HomeActivity`, when the screen goes dark, hide the buttons and show what should stand there at rest, such as a clock. The
first touch brings the buttons back:

```java
@Override protected void onStop() {
    super.onStop();
    if (!getSystemService(PowerManager.class).isInteractive()) showResting(true);   // your own code
}
```

It is a look, not a protection: anyone can touch it. A device with a PIN keeps Android's lock screen.

### 8. Lock it

Build the app and follow the [guide](setup.md) from step 5 on. If the sample is still on the device,
remove it first as in [For good](setup.md#for-good-remove-everything); only one app can hold the lock. To try a new version later, install it over the old one with
`adb install -r`; the lock stays.
