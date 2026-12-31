<div align="center">

# 🥁 Couch Drums

**Your sofa is a drum kit. Your phone just doesn't know it yet.**

Prop the phone up, grab two sticks (rulers will do), hit the pillows, and a real metal kit plays.

![Android 9+](https://img.shields.io/badge/Android-9%2B-C6FF3D?style=flat-square&labelColor=0F1015)
![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Compose-A78BFA?style=flat-square&labelColor=0F1015)
![Works offline](https://img.shields.io/badge/internet-not%20needed-2EE6B0?style=flat-square&labelColor=0F1015)
![English and Russian](https://img.shields.io/badge/language-EN%20%7C%20RU-FFB02E?style=flat-square&labelColor=0F1015)

<img src="docs/play.gif" width="860" alt="A groove on the Couch Drums screen: glowing drums over a sofa light up with every hit">

### [⬇ Download the APK](https://maxims.top/couchdrums/) · [▶ Trailer](https://www.youtube.com/shorts/asihQPD5Byg)

</div>

## What it does

- **You choose where the drums are.** Hit a spot four times and that spot is now a snare. Nine drums: hi-hat, snare, tom, floor tom, two crashes, ride and two kicks.
- **Only your hands need to be in the picture.** No face, no feet. Sit down and play. Kicks can be played by hand or, if you like, by foot.
- **Soft hits are soft.** The strength of each blow changes the sound, and the samples come from a real recorded kit.
- **Record and take it with you.** Every take exports to **WAV** or to **MIDI** for your music editor.
- **Quiet mode.** Play in the air, with no pillows at all.
- **Private.** The app has no internet permission. Video and sound never leave the phone.

<div align="center">
<img src="docs/welcome.png" width="200" alt="Welcome screen">
<img src="docs/teach.png" width="200" alt="Teaching the kit: hit the snare four times">
<img src="docs/takes.png" width="200" alt="Recorded takes with WAV and MIDI export">
<img src="docs/settings.png" width="200" alt="Settings">
</div>

## How to play

1. Stand the phone so that the camera sees your hands and the pillows.
2. Pick a drum on the screen and hit its place four times. Repeat for the others.
3. Play.

Good light helps a lot. In a dark room, or with the phone far away, the camera loses the hands.

## How it works

A pillow makes nearly the same thud wherever you hit it, so sound alone can't tell a snare from a crash. A camera can, but it is late: by the time a frame has been analysed, the hit is about 70 ms old, and a drummer hears that. So each does what it is good at:

```mermaid
flowchart LR
    M["🎤 Microphone<br/>when, and how hard"] --> T
    C["📷 Camera<br/>where the hands are"] --> T
    T{"Which drum?<br/>a guess from the swing"} --> S["🔊 Sound, right away"]
    C -. "0.2 s later: the exact answer" .-> L["🧠 Learns from<br/>the wrong guesses"]
    L -.-> T
    L -.-> R["🎼 The take keeps<br/>the exact answers"]
```

The drum sounds the moment the microphone hears the blow, using a guess based on where the stick is heading. When the camera catches up, the app compares, remembers and guesses better next time. That is also why a recording is a little more accurate than the live sound.

If the hands are hard to see, the app falls back to the movement in the picture.

| Where to look | What is there |
| --- | --- |
| [`core/Onset.kt`](app/src/main/java/top/maxims/couchdrums/core/Onset.kt) | Finds blows in the microphone signal |
| [`core/Tracker.kt`](app/src/main/java/top/maxims/couchdrums/core/Tracker.kt) | Decides which drum it was, and learns |
| [`core/Motion.kt`](app/src/main/java/top/maxims/couchdrums/core/Motion.kt) | Recognises a drum by movement alone |
| [`core/Mixer.kt`](app/src/main/java/top/maxims/couchdrums/core/Mixer.kt) | Plays the samples |
| [`core/Take.kt`](app/src/main/java/top/maxims/couchdrums/core/Take.kt) | Recordings, WAV and MIDI |
| [`Vision.kt`](app/src/main/java/top/maxims/couchdrums/Vision.kt) | CameraX and MediaPipe |
| [`ui/`](app/src/main/java/top/maxims/couchdrums/ui) | The screens and the glowing kit |

`core/` and `ui/` contain no Android code. The tests run a pretend drummer through the whole chain, and the pictures on this page are drawn on a computer by the app's own screens.

## Build it

You need JDK 17 and the Android SDK.

```bash
git clone https://github.com/msveshnikov/couchdrums.git
cd couchdrums
tools/get_models.sh              # hand and body models, needed once
./gradlew :app:assembleDebug     # the app
./gradlew :app:testDebugUnitTest # the pretend drummer
./gradlew :preview:shots         # pictures of the screens
```

<details>
<summary>Notes for releases</summary>

- Run `tools/check_release.sh` before every release. It starts the trackers inside the shrunk code. Version 0.1 saw nobody, because shrinking had broken MediaPipe's logging, and only the release build was affected.
- Signing: `keystore.properties` and the key itself are not in git.
- Google Play needs SDK 36: `./gradlew :app:bundleRelease`.
- On an ARM Linux machine add `-Psdk=34 -Pandroid.aapt2FromMavenOverride=/usr/bin/aapt2`.
- MediaPipe normally sends usage statistics to Google. Here they end in an empty stand-in, `com/google/android/datatransport`.

</details>

## Thanks

- **Drum samples** provided by [DrumGizmo.org](https://drumgizmo.org): MuldjordKit, CC BY 4.0, cut and levelled by [`tools/make_kit.py`](tools/make_kit.py)
- **Hand and body tracking**: Google MediaPipe, Apache 2.0
- **Fonts**: Unbounded and JetBrains Mono, OFL

Full texts are in [`licenses/`](licenses).
