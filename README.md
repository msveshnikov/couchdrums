# Couch Drums

Android app: the phone watches you hit sofa pillows and plays a metal drum kit. Kotlin + Compose, `top.maxims.couchdrums`.

- The microphone catches the moment and strength of a blow (`core/Onset.kt`), the camera tells which of the nine drums it was
  (`Vision.kt` = CameraX + MediaPipe hands, body only for feet or tiny hands, `core/Tracker.kt`). The camera is about 70 ms late, so the tracker guesses from the swing,
  gets the exact answer 0.2 s later and learns from it. A take keeps the exact answers.
- `core/` and `ui/` have no Android in them: tests with a pretend drummer (`CoreTest`), pictures of the screens (`:preview:shots`).
- No internet permission. MediaPipe's statistics end in the stand-in `com/google/android/datatransport`.
- Sounds: MuldjordKit (CC BY 4.0, "Drum samples provided by DrumGizmo.org"), made by `tools/make_kit.py` from github.com/freepats/muldjordkit.
- `app/src/main/assets/{hand,pose}.task` are not in git: `hand_landmarker` and `pose_landmarker_lite` float16 from storage.googleapis.com/mediapipe-models: run `tools/get_models.sh` once before building.
- Before a release run `tools/check_release.sh`: it starts the trackers in the shrunk code (0.1 saw nobody because R8 broke MediaPipe's journal).
- Build: `./gradlew clean :app:assembleRelease`; on the ARM server add `-Psdk=34 -Pandroid.aapt2FromMavenOverride=/usr/bin/aapt2`.
  Google Play needs SDK 36: `./gradlew :app:bundleRelease` on the PC. Key: `keystore.properties` + `~/.android/couchdrums.keystore`, not in git.
