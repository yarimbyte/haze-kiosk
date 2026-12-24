# A hologram that speaks

[🇹🇷 Türkçe](hologram.tr.md) · [Back to the README](../README.md)

`FaceView` can show a speaking hologram instead of the face drawn by lines. It breathes, blinks, turns its head and moves its
mouth with the voice. All of it runs on the device, without an AI model.

## Show it

[Make one from your own video](#make-one-from-your-own-video), put its folder into the assets of your app and name it. No
ready-made one comes with the library.

```java
face.setHologram("hologram");
```

The face drawn by lines stays where a hologram cannot be read. The mouth needs Android 13; before that the figure moves and
blinks with its mouth shut.

## Let it speak

`VoicePlayer` plays a sentence and the lips follow what is heard. The sentence is a WAV file, which Android's own voice writes
with `synthesizeToFile`. Play it on a thread of its own; `wav` holds the bytes of the file:

```java
face.setState(FaceView.State.SPEAKING);
new Thread(() -> {
    try {
        new VoicePlayer().play(wav);   // returns when the sentence is over
    } catch (IOException e) {
        Log.w("Face", "not played", e);
    }
    face.post(() -> face.setState(FaceView.State.IDLE));
}).start();
```

The mouth opens as loud as the voice is. If your voice can tell its letters, the mouth takes their shape. Write every letter and
how long it is heard, in hundredths of a second, with `_` for a pause:

```java
new VoicePlayer().play(wav, "m7 e10 r6 h4 a12 b6 a12 _20");
```

- Small letters are read as Turkish, which is spoken as it is written.
- For any other language name the shape of the mouth with a capital: `A` `E` `I` `O` `U` for the vowels, `M` for shut lips
  (m, b, p), `F` for the lip at the teeth (f, v), `N` for the other consonants. "Hello" is `N5 E9 N8 O20`.
- The times may also be in the file, in a chunk named `ltrs` after the samples.

`stop()` ends the sentence at once. Take a new `VoicePlayer` for the next one.

If your app plays the sound itself, tell only how loud it is with `face.setLevel(0.6f)`.

## Expressions

```java
face.show("smile");
```

An expression is shown once, as soon as nobody speaks or thinks. `smile` and `surprise` are names you give to
parts of your clip; any other name works too. One named `think` comes by itself in the state `THINKING`.

## Make one from your own video

Use a face you have the right to use. You need [uv](https://docs.astral.sh/uv/) on a computer.

**The clip.** Head and shoulders, looking at the camera, on black, evenly lit, 24 pictures a second. It needs these parts, in any
order: about three seconds silent with the mouth shut, four or more seconds talking that begin and end with the mouth shut, and
one part per expression that begins at rest and stays at its end.

**The settings.** Copy [`scripts/hologram-example.toml`](../scripts/hologram-example.toml) and put your clip's numbers in
place of the ones there. To find them, let the script draw rulers over your clip:

```sh
uv run scripts/make-hologram.py my.toml my.mp4 look --look
```

| Picture | What to read from it |
|---|---|
| `frames.png` | The numbers of the frames: where each loop begins and ends, and one frame each with the mouth `closed`, `resting` (lips just apart) and `open` with both rows of teeth |
| `face.png` | The points under `[face]`, `framing` and `shoulders` |
| `closed.png` | The `corners` of the lips and the `seam`, the line between them |
| `open.png` | The lower edge of the `upper_teeth`, the upper edge of the `lower_teeth`, and `gums`: the rows above and below which lips cover the teeth |

The first two are always written. The last two follow once the settings fit your clip, so run it again after you have filled in
`[face]`; the mouth lies in the middle of them when the points are right.

| Setting | What it is |
|---|---|
| `fps` | How many pictures a second your clip has |
| `framing` | The part of the clip that is shown: left, top, width, height |
| `shoulders` | The row from which the body goes from side to side without a gap |
| `frame` under `[face]` | The frame all others are compared with: mouth shut, looking at the camera. `face.png` shows it |
| `brows`, `eyes` | The middle of each brow and each eye, the left one in the picture first |
| `nose` | The base of the nose, right above the upper lip; the place of the mouth is taken from it |
| `corners` under `[face]` | The two corners of the shut mouth |
| `lips` | The middle of the upper lip, then of the lower one |
| `chin` | The lower edge of the chin |
| `[loops]` | `idle` first, then `talk`, then the expressions under names of your own |

A loop with `play = "back"` goes back the way it came;
`"around"` starts over and needs an end that fits its beginning. If the silent part has no blink, take one from another part with
`blink = { frames = [137, 149], at = 30 }`: the frames of the clip, and the picture of the loop, counted from 0, where it begins.

**The hologram.**

```sh
uv run scripts/make-hologram.py my.toml my.mp4 app/src/main/assets/hologram
```
