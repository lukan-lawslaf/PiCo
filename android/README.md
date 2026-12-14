# Pico for Android · 0.2

Install **build/Pico.apk** on an ARM64 phone with Android 8 or later. This local test build is signed with a development key. Keep the key private and use the same key for upgrades. App ID is `dev.pico.assistant`.

## Try it in airplane mode

1. Open Pico. Tap the keyboard button to the left of the gold mic, then use your keyboard’s dictation button. This route needs no microphone permission for Pico.
2. Say **Set a timer for ten seconds**. Check the text and tap the upward arrow. The shortcuts also fill the field for review.
3. Allow notifications for background alerts. Keep Pico visible for the first test. Check the countdown, spoken confirmation and spoken expiry. The speaker icon toggles voice replies.
4. Try **10 second ka timer lagao**, **ten seconds**, **cancel timer**, **what time is it?**, **open Camera** or **set an alarm for 7 AM**. Check the requested alarm in your phone's Clock app.
5. To test Pico’s separate microphone, tap the gold mic and allow recording. This requires an installed Android 12+ on-device English recognizer. Tap again to finish. You can edit before sending. The side bars react to volume if the recognizer reports it.
6. Tap Pico to make it jump, or open the history button to the right of the mic to review this session. Clearing history leaves any active timer running.

## What runs locally

- The app has no Internet permission. Android's keyboard and speech services are separate apps. Test the actual keyboard and installed language packs offline.
- English and common Hindi timer phrases are parsed into one duration between one second and 24 hours. For an available ARM64 engine, Pico asks Cactus Needle 3 to validate a normalized English timer request. A mismatched result prompts for yes or no. Without the native library the parser handles timers alone.
- One active timer is supported. The foreground countdown uses elapsed time. Android can delay the background notification to save power. Force-stop and reboot end timers. Voice replies and spoken expiry require an installed offline English TTS voice. While in the background, Pico uses a notification.
- Time, date, Clock alarms and exact app names use Android APIs. Opening Camera does not capture a photo. This version has no general LFM chat, vision, wake word or continuous listening.
- The model and Cactus runtime use pinned revisions in `setup_needle.py`. Their Apache 2.0 license is included in the full APK.

## Build from source

Use Python 3.11+, a JDK with Java 8 target support, and Android CLI. Set JAVA_HOME to the JDK and ANDROID_HOME to the SDK if needed. From this directory run

```powershell
android sdk install platforms/android-36 build-tools/36.0.0 platform-tools ndk/27.2.12479018
python setup_needle.py
python build.py
android analyze --analysis=basic,permissions build/Pico.apk
```

The first setup downloads missing native inputs and verifies SHA-256 digests. The build script uses aapt2, javac, D8, zipalign and apksigner. It generates a local debug key on first use. For x86 emulators without ARM translation use `python build.py --lite` to produce a separate parser-only APK.

To run parser checks locally

```powershell
javac -encoding UTF-8 --release 8 -d build/tests app/src/main/java/dev/pico/assistant/TimerParser.java tests/TimerParserTest.java
java -cp build/tests TimerParserTest
```
