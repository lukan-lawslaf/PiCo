# Pico for Android · 0.6

Install **build/Pico.apk** on an ARM64 phone with Android 8 or later. This local test build is signed with a development key. Keep the key private and use the same key for upgrades. App ID is `dev.pico.assistant`.

[Home](../docs/home-0.6.png) · [Reply](../docs/reply-0.6.png) · [Activity](../docs/activity-0.6.png) · [Architecture walkthrough](../docs/inside-pico.html)

## Try it in airplane mode

1. Open Pico. Tap the keyboard button to the left of the gold mic, then use your keyboard’s dictation button. This route needs no microphone permission for Pico.
2. Say **Set a timer for ten seconds**. Check the text and tap the upward arrow. The shortcuts also fill the field for review.
3. Allow notifications for background alerts. Keep Pico visible for the first test. Check the countdown, spoken confirmation and spoken expiry. The speaker icon toggles voice replies.
4. Try **10 second ka timer lagao**, **ten seconds**, **cancel timer**, **what time is it?**, **open Camera** or **set an alarm for 7 AM**. Check the requested alarm in your phone's Clock app.
5. To test Pico’s separate microphone, tap the gold mic and allow recording while using the app. This requires an Android 12+ on-device English recognizer. On Android 13 and later Pico checks installed English packs before listening. If the service cannot report its packs, Pico tries the phone’s English locale and other offline English variants. Keyboard dictation uses a separate service. Tap again to finish and review the transcript before sending.
6. Tap the orbiting globe to animate it, or open the history button to the right of the mic to review this session. Clearing history leaves any active timer running.
7. Ask **What is the capital of France?** and then **What country is that city in?** The LFM2.5 indicator appears during local chat. The globe slides down to make room for longer answers. Scroll the reply on the home screen to read the rest.
8. Try **Remove my timer**, **timer band karo** or **cancel my 10-minute timer**. A duration must match the timer's original length. Pico leaves a different timer running.
9. **Cancel my 7 AM alarm** or **cancel my next alarm** asks Android Clock to dismiss one occurrence. **Cancel alarm** lets Clock choose the only alarm or show a selection. Check the result in Clock. For repeating alarms this skips the upcoming occurrence. Say **show alarms** to turn a recurring alarm off or delete it in Clock.

## Routing and tools

Tap **Tools** on the home screen to try 26 editable examples. Open **Activity** with the history button and tap **Route** to see the latest routing decision and model scores. A score measures model confidence and can still be wrong.

```mermaid
flowchart TD
    Q[Original input] --> N[Needle 3 and 26 tool schemas]
    N --> V{One confident grounded call?}
    V -->|Yes| A[Validate original arguments and permissions]
    V -->|No| L[LFM2.5 local fallback]
    L -->|Chat| R[Answer]
    L -->|Missing details| C[Clarify]
    L -->|Rewrite| T[Retry Needle once]
    T -->|Verified| A
    T -->|Uncertain| C
    C -->|User confirms a specific proposal| A
    A --> D[Android or local tool]
    D --> R
    R --> S[Display and optional speech]
```

- Java reads `assets/tools.json`, groups the schemas and passes UTF-8 input to the native bridge. Needle sees all 26 tools on the first call. A retry with a recognized target sees its family only, such as the three vision tools. A single call must score at least 0.70, pass the model's negation and grounding checks, and match the independent Java evidence check before automatic execution. This provisional threshold needs broader evaluation. Ambiguous or incomplete commands can require a new full request. Explicit negation can stop routing early.
- Java checks the original intent and values. It also guides LFM toward ordinary conversation, clarification or one rewrite. Unverified actions require review or clarification. Recognized actions are executed one at a time. Free-form replies never execute. Confirmations come from the tool. Clock, Calendar, Messages, WhatsApp and the dialer own final completion.
- **Phone** supports media volume, torch, battery and selected settings screens. **Communication** asks for contact access on demand. Choose or verify a phone number before handing off a draft, chat or dial request. Sending or calling requires your action in the receiving app.
- **Notes and memory** use private framework SQLite with literal case-normalized substring search. Use “Remember my bike is blue”, “Recall bike” and “Forget bike”. Deletion needs confirmation. Clearing activity leaves saved data intact. Memory is explicitly retrieved, not injected into chat. Avoid storing secrets.
- **Reminders** use local notifications and inexact alarms, restored on reboot. **Calendar** opens an editable one-hour draft. Use “Remind me to stretch in 10 minutes” or “Create a calendar event for dentist tomorrow at 7 pm”.
- **Vision** loads Cactus Mirage lazily. Select a photo for description or OCR and a saved screenshot for screen description. Pico has no continuous screen capture. The model shares Needle's native runtime and stays loaded until process exit. OCR and descriptions can be incomplete.

## What runs locally

- The app has no Internet permission. Android's keyboard and speech services are separate apps. Test the actual keyboard and installed language packs offline.
- Timer durations support English and common Hindi phrases between one second and 24 hours.
- One active timer is supported. The foreground countdown uses elapsed time. Android can delay the background notification to save power. Force-stop and reboot end timers. Voice replies and spoken expiry require an installed offline English TTS voice. While in the background, Pico uses a notification.
- Time, date, Clock alarms and app launching use Android APIs. Try **Open Clash Royal**, **launch Whats App** or **Chrome kholo**. A unique exact name or recognized alias can open immediately. Partial names, possible typos and ambiguous matches show a chooser. For requests like **Open WhatsApp and send a message**, Pico offers to open the app only.
- Other questions use LiquidAI LFM2.5-350M INT4, loaded on the first fallback request. It is prompted for short English answers with temperature 0.1 and a 96-token output limit. It can make mistakes. Only the most recent short chat pair is supplied as context. Clearing activity or recreating the activity resets that context. Chat answers are display and speech only.
- The LFM library needs ARM64 FP16 and dot product instructions. The worker releases the model when Pico stops or after 60 seconds of chat inactivity. The signed APK stores 148 uncompressed, page-aligned tensors so Cactus can map them directly. Only small config and tokenizer files are copied to app storage.
- Needle 3 uses the Cactus runtime pinned in `setup_needle.py`. LFM uses Cactus v1.14 pinned in `setup_lfm.py` for its flat INT4 bundle. They have different C interfaces and are linked separately. The LFM build excludes telemetry and cloud transport. The full APK includes both engine licenses. Check the [LiquidAI model terms](https://huggingface.co/LiquidAI/LFM2.5-350M) before redistribution.
- Opening Camera does not capture a photo. Wake word and continuous listening are not included.

## Build from source

Use Python 3.11+, a JDK with Java 8 target support, and Android CLI. Set JAVA_HOME to the JDK and ANDROID_HOME to the SDK if needed. From this directory run

```powershell
android sdk install platforms/android-36 build-tools/36.0.0 platform-tools ndk/27.2.12479018 cmake/3.31.6
python -m pip install huggingface_hub
python setup_needle.py
python setup_lfm.py
python build.py
android analyze --analysis=basic,permissions build/Pico.apk
```

The first setup needs Git and internet access. It downloads missing native inputs and verifies pinned commits and SHA-256 digests. The build script uses aapt2, javac, D8, zipalign and apksigner. It generates a local debug key on first use. For x86 emulators without ARM translation use `python build.py --lite` to produce a separate APK with no native models. In this mode recognized commands can require manual confirmation and chat and vision are unavailable.

## Phone smoke test

With one authorized phone connected, use the same development key for both APKs. The test checks timer inference before and after chat, records per-reply elapsed time and process PSS in KiB, reloads LFM, then submits a simulated transcript in the real activity. It does not create a timer or record audio.

```powershell
python tests/chat/build_test.py
adb install -r build/Pico.apk
adb install build/chat/Pico-lite.apk
adb shell am instrument -w dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite cancel dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite routes dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite reading dev.pico.assistant.check/.Probe > build/reading.txt
adb uninstall dev.pico.assistant.check
```

The optional second suite directly tests the action executor and intercepts the alarm dismissal before Clock receives it. If no timer is running, it creates a temporary Pico timer, checks that a mismatched duration leaves it running, then cancels it.

The routes suite checks 26 tool proposals without dispatching them, plus chat, safety, retries and a synthetic Mirage image. It exercises SQLite inside a rolled-back transaction. A correct proposal can still require confirmation.

Run the reading suite with no active timer. It checks reply length, companion placement, scrolling to the end and scroll reset. It renders Pico's own views with synthetic replies and writes base64 PNG chunks to the instrumentation output. Keep the redirected output under `build/`.

To run parser checks locally

```powershell
javac -encoding UTF-8 --release 8 -d build/tests app/src/main/java/dev/pico/assistant/TimerParser.java tests/TimerParserTest.java
java -cp build/tests TimerParserTest
javac -encoding UTF-8 --release 8 -cp build/tests -d build/tests app/src/main/java/dev/pico/assistant/CancelRequest.java tests/CancelTest.java
java -cp build/tests dev.pico.assistant.CancelTest
javac -encoding UTF-8 --release 8 -cp build/tests -d build/tests app/src/main/java/dev/pico/assistant/LocalWhen.java tests/LocalWhenTest.java
java -cp build/tests dev.pico.assistant.LocalWhenTest
javac -encoding UTF-8 --release 8 -d build/tests app/src/main/java/dev/pico/assistant/AppRequest.java app/src/main/java/dev/pico/assistant/EnglishPacks.java tests/AppVoiceTest.java
java -cp build/tests dev.pico.assistant.AppVoiceTest
```
