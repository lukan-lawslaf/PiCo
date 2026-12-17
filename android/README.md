# Pico for Android · 0.8

Install **build/Pico-English.apk** for the fine-tuned model or **build/Pico.apk** for stock LFM on an ARM64 phone with Android 8 or later. This local test build is signed with a development key. Keep the key private and use the same key for upgrades. App ID is `dev.pico.assistant`.

0.6 previews · [Home](../docs/home-0.6.png) · [Reply](../docs/reply-0.6.png) · [Activity](../docs/activity-0.6.png) · [Architecture walkthrough](../docs/inside-pico.html)

## Online mode and Live voice

1. Open **Settings → Online mode**. The default HTTPS API base is `https://openrouter.ai/api/v1` and the model is [Nemotron 3.5 Super VL free](https://openrouter.ai/nvidia/nemotron-3.5-super-vl:free). Enter a key, enable **Use when connected**, then tap **Save settings**. An empty key field keeps an existing credential for the same API base. **Remove saved key** clears the provider settings and disables online mode.
2. Other providers need a compatible `POST /chat/completions` endpoint with Bearer authentication. Enter the base without that suffix and a chat model ID. For a text-only model without function calling, turn off **Allow tool proposals**. **Device actions** is the master switch across both routes.
3. **Double-check with Decider** is optional and OpenRouter-specific. This sends the current request and proposed arguments to [Perplexity Decider via the Decisions API](https://openrouter.ai/docs/guides/features/decisions) for an extra judgment. It consumes a second request on tool turns. A mismatch, refusal or failed check blocks the proposal.
4. Try “Explain gravity using a simple example”, followed by “Create a short PDF lesson about gravity”. Review the draft and choose where to save the file. **Activity → Save latest reply as PDF** also works offline. Exports are plain text with line wrapping and pagination.
5. With voice replies enabled, tap **Live voice**, grant microphone access and tap again to start. Android listens for one English turn at a time, submits the transcript automatically, speaks the reply, then reopens the mic after playback. Tap **Stop live** or leave Pico to stop. Silence, errors and action reviews end the session. This requires an on-device Android 12+ recognizer, installed English speech data and an offline English TTS voice. The regular mic still creates a draft.

The app now requests network access. With online mode disabled, inference stays local. With online mode enabled, Pico checks Android connectivity for each request. Without a validated connection it uses the offline route and displays a notice. A failed online request ends with an error and is never automatically retried as a phone action. Online mode remains armed when connectivity returns.

Online requests contain text, up to four previous online chat exchanges and, when permitted, tool schemas. The provider receives any sensitive details you include in your words. Check provider policies and pricing before enabling this. NVIDIA's free endpoint asks users to exclude personal and confidential information. Audio, photo attachments, local memory, offline chat and device results stay out of this request history. **Clear activity** resets both chat contexts. The key is encrypted with Android Keystore AES-GCM and bound to the exact HTTPS base. Changing providers requires entering a new key. Redirects are disabled. The build never reads a developer key.

Online mode bypasses Needle and LFM for text. The selected model can propose the existing 42 Android tools plus `create_pdf`. Only structured native tool calls can run. Pico checks schemas, ranges, the existing negation veto and a two-action limit, then requires user review for every online action. PDF drafts must be standalone. The local execution handlers and Android permissions still apply. There is no unrestricted UI automation or remote tool-result loop.

### Development checks

Build the helper with `python tests/chat/build_test.py` and install it on the test phone. Run `adb shell am instrument -w -e suite copilot dev.pico.assistant.check/.Probe` for synthetic speech, PDF rendering, schema rejection and key-binding checks. The optional `cloudpdf` suite uses an already saved OpenRouter test key for a synthetic lesson and cancels the preview. `python tests/openrouter_smoke.py` runs four synthetic requests from the computer. `python tests/cloud_usb.py --serial SERIAL` tests the Android client over USB. Add `--save` only to provision a personal device with online mode disabled. Both scripts read `OPENROUTER_API_KEY` or the ignored project `.env` file. Remove the helper with `adb uninstall dev.pico.assistant.check` after testing.

## Offline features from 0.7

- **Settings → Device actions · Needle offline** starts on and persists across launches. Switch it off to send typed and dictated input straight to LFM without tool selection or execution. Pending steps are dropped. Timers already running continue. Explicit photo attachments still use Mirage and LFM. The offline indicator changes to **Chat only**.
- **Settings → Review uncertain actions** controls extra review for validated retries, low scores recovered by a second pass and actions without arguments. Pairs always need review. Other validated single actions can run immediately. Memory deletion, permissions and final handoffs can still require review.
- **Camera → Camera or Gallery** works from the home shortcuts and the message field. Pick or take one photo, review the thumbnail and type a question. Send an empty question for a description, or remove the attachment with its close button. The camera writes a temporary file in Pico's private cache. Pico discards it after analysis, cancellation or removal.
- **Photo answers** use Mirage to extract the scene, objects and text. LFM2.5-350M answers the submitted question from those observations. It cannot see details Mirage missed. Only the first 1,450 characters of observations enter the image prompt. A validated extract_text tool reads OCR directly. If LFM is unavailable, Pico labels the Mirage fallback. Photo replies never become commands.

## Try it in airplane mode

1. Open Pico. Tap the keyboard button to the left of the gold mic, then use your keyboard’s dictation button. This route needs no microphone permission for Pico.
2. Say **Set a timer for 10 seconds**. Check the text and tap the upward arrow. The shortcuts also fill the field for review.
3. Allow notifications for background alerts. Keep Pico visible for the first test. Check the countdown, spoken confirmation and spoken expiry. The speaker icon toggles voice replies.
4. Try **stop the timer**, **what time is it?** or **check battery level**. Even a correct prediction can fall below the threshold.
5. To test Pico’s separate microphone, tap the gold mic and allow recording while using the app. This requires an Android 12+ on-device English recognizer. On Android 13 and later Pico checks installed English packs before listening. If the service cannot report its packs, Pico tries the phone’s English locale and other offline English variants. Keyboard dictation uses a separate service. Tap again to finish and review the transcript before sending.
6. Tap the orbiting globe to animate it, or open the history button to the right of the mic to review this session. Clearing history leaves any active timer running.
7. Ask **What is the capital of France?** and then **What country is that city in?** Open Activity and tap Route to inspect the model path. The globe slides down to make room for longer answers. Scroll the reply on the home screen to read the rest.
8. Check the result of any alarm request in Android Clock. Calendar and message drafts require completion in their apps.

## Routing and tools

Tap **Tools** in action mode for selected examples that passed the phone checks. All 42 tools remain registered. Open **Activity → Route** to see the latest decision and scores. See the [comparison of 42 and 19 tools](tests/results/registry-check.md).

```mermaid
flowchart TD
    Q[Original user text] --> E{Needle enabled?}
    E -->|Off| R
    E -->|On| P{App launch or dial rule?}
    P -->|Match| N[Needle 3 with one tool]
    P -->|Other| M[Needle 3 with 42 tools]
    M --> H[Validate agreement across two tool orders] --> V
    N --> V{Validated and at least one score at 75 percent?}
    V -->|One| K
    V -->|More than two| C
    V -->|Multiple| B[Review all steps in order]
    B -->|Approved| A
    V -->|No| L[Local LFM 1024 tokens]
    X[Recent turns, related memory and active timer] --> L
    L -->|CHAT| R[Generate answer]
    L -->|ASK or invalid| C[Request clarification]
    L -->|WORK| W[Rewrite once]
    W --> T[Fresh Needle 3 with same rule check]
    T -->|Same checks pass| K[Review batches and optionally single retries]
    K -->|Approved or no review needed| A[Android permissions and tool execution]
    T -->|Other results| C
    A --> D[Actual tool result]
    D --> S[Display and optional speech]
    R --> S
    C --> S
```

- Two owner-approved patterns in [tools.json](app/src/main/assets/tools.json) handle app launches and dialing. Java selects a single schema for an explicit match, then Needle extracts the app or contact. The Activity route labels this decision. Other requests go to all 42 tools. A standalone launch or dial needs an original rule match. An unfocused multi-call sequence including a launch or dial goes to manual review. Both attempts require a successful response at 0.75–1.00 inclusive, no reported negation or ungrounded arguments, and a matching schema. Java checks required fields, types, ranges, dates and literal argument presence in the original words. Its existing negation and conditional veto can block an action. These checks cannot select a replacement tool. They can reject equivalent forms such as “7:30 PM” and “19:30”. Confidence alone cannot verify intent.
- For a structurally valid general prediction, run the same query in a fresh context with the tool order reversed. Both predictions must agree on function names, order, argument types and values (ignoring string case). At least one must score 75% or higher. The two approved single-schema paths retain their original 75% gate. Disagreement cannot directly execute a tool. LFM can rewrite once and the new request faces the same checks. These are two views of one model, so they can share errors.
- Pico rejects more than two predicted actions without truncation. The limit applies to the returned array, including suppressed calls. It cannot detect actions the model omitted. A retry cannot shrink a pair. No keyword splitting, phrase repair or extra triggers. Review both steps before continuing. After a handoff or an asynchronous step, tap **Review next** in Pico. A new request clears the queue. Canceling cannot undo earlier actions.
- Two separately linked copies of the Cactus Needle runtime keep the two schema prefixes resident after first use. The APK has one Needle weight asset. The second runtime loads lazily. Cold initialization and switching from a focused schema can still be slow.
- **Demo tools** add selected-photo moves and Trash via Android review (Android 11+), Pictures folders, filename search in a chosen folder, screenshots of Pico's window, HTTP(S) browser handoff, music search and controls, app brightness and accent, relative adjustments, settings panels and speech. For a photo filter, you pick the matching photos. Restricted settings require a manual change. The OS or receiving app may decline a handoff or need connectivity. Message sending opens a draft for review. SOS offers an empty dialer only. Pico cannot summon emergency services.
- [42-tool tests](tests/results/multi-summary.md) measure Needle on its own. The old 27-tool benchmark and schema experiments are historical.
- On fallback the LFM decoder chooses among three trained labels using distinct first tokens with equal vocabulary bias. Only WORK can lead to another Needle prediction. LFM text never directly executes. ASK, unavailable models and failed retries use a generic clarification UI. Android dispatches the accepted function and handles app name resolution, duration checks on cancellation, permissions and confirmation dialogs.
- [Phone comparisons](tests/results/schema-comparison.md) separate raw calls from validated proposals. The original benchmark has 37 requests and 22 controls. [Additional tests](tests/results/camera.md) include camera commands. No benchmark performs real device actions.
- **Phone** supports media volume, torch, battery and selected settings screens. **Communication** asks for contact access on demand. Choose or verify a phone number before handing off a draft, chat or dial request. Sending or calling requires your action in the receiving app.
- **Notes and memory** use private framework SQLite with literal case-normalized substring search. Use “Remember my bike is blue”, “Recall bike” and “Forget bike”. Deletion needs confirmation. Clearing activity leaves saved data intact. Up to two related saved facts can enter LFM context automatically through local word matching. Avoid storing secrets.
- **Reminders** use local notifications and inexact alarms, restored on reboot. **Calendar** opens an editable one-hour draft. Use “Remind me to stretch in 10 minutes” or “Create a calendar event for dentist tomorrow at 7 pm”.
- **Take a photo** opens the Android still camera. The user operates the shutter. A separate attachment control sends a selected photo to Mirage.
- **Vision** loads Cactus Mirage lazily. Capture or select a photo for description or OCR and a saved screenshot for screen description. Pico has no continuous screen capture. The model shares Needle's native runtime and stays loaded until process exit. OCR and descriptions can be incomplete.

## What runs locally

- Android's keyboard and speech services are separate apps. Test the actual keyboard and installed language packs offline.
- The timer tool requires an integer from 1 to 86,400 seconds. Use digits and seconds for the most direct test.
- One active timer is supported. The foreground countdown uses elapsed time. Android can delay the background notification to save power. Force-stop and reboot end timers. Voice replies and spoken expiry require an installed offline English TTS voice. While in the background, Pico uses a notification.
- Time, date, Clock alarms and app launching use Android APIs. A unique name or recognized alias can open immediately. Partial names, possible typos and ambiguous matches can show a chooser.
- Cactus LFM2.5-350M INT4 uses at most 928 formatted input tokens and 96 output tokens. Text generation uses temperature 0.1. Context can include three recent chat or tool-result pairs, up to two relevant saved facts and remaining time on Pico’s active timer. Older pairs drop first, then optional data. Oversize requests fail closed. Clearing activity resets recent turns. Explicit photo attachments use a separate Mirage pipeline.
- The LFM library needs ARM64 FP16 and dot product instructions. The worker releases the model when Pico stops or after 60 seconds of chat inactivity. The signed APK stores 148 uncompressed, page-aligned tensors so Cactus can map them directly. Only small config and tokenizer files are copied to app storage.
- Needle 3 uses the Cactus runtime pinned in `setup_needle.py`. LFM uses Cactus v1.14 pinned in `setup_lfm.py` for its flat INT4 bundle. They have different C interfaces and are linked separately. The LFM build excludes telemetry and cloud transport. The full APK includes both engine licenses. Check the [LiquidAI model terms](https://huggingface.co/LiquidAI/LFM2.5-350M) before redistribution.
- The “Open Camera” app command launches the camera app. Use the camera shortcut inside Pico to attach a photo. Live voice has no wake word or background listening.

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

The first setup needs Git and internet access. It downloads missing native inputs and verifies pinned commits and SHA-256 digests. The build script uses aapt2, javac, D8, zipalign and apksigner. It generates a local debug key on first use. For x86 emulators without ARM translation use `python build.py --lite` to produce a separate APK with no native models. The lite build has no model routing, chat or vision.

## Pico English test build

The separate `0.8-english-copilot` build uses the merged Pico English LoRA in the existing Cactus v1.14 runtime. It keeps the same app ID and development key, with version code 9 for in-place updates. The default build continues to use the stock INT4 weights. Each build has one LFM bundle. The signed bundle digest selects the metadata cache so that changing models never reuses a different tokenizer.

Use [the Colab export notebook](../training/final/Pico-English-Export.ipynb) to inspect or reproduce the merge from the verified adapter. It checks a next-token prediction against the unmerged adapter, then converts in a fresh directory. The distributed ZIP is pinned by both its archive checksum and its model content. A newly generated ZIP may differ because of timestamps. Review and verify a new export separately before replacing pins.

After the initial Android setup above, build from the reviewed export using Python 3.11 or newer.

```powershell
python english_bundle.py "$HOME/Downloads/Pico-English-Cactus-INT4.zip"
python build.py --english
python tests/chat/build_test.py
adb install -r build/Pico-English.apk
adb install -r build/chat/Pico-lite.apk
adb shell am instrument -w -e suite english dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite needle dev.pico.assistant.check/.Probe > build/needle-only.txt
adb shell am instrument -w -e suite model dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite context dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite rules dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite trial -e variant camera dev.pico.assistant.check/.Probe > build/schema-camera.txt
adb shell am instrument -w -e suite trial -e variant live dev.pico.assistant.check/.Probe > build/schema-live.txt
adb shell am instrument -w -e suite compare dev.pico.assistant.check/.Probe > build/compare.txt
adb uninstall dev.pico.assistant.check
```

Install the English build and test helper, then run these commands from the android directory. The first two suites use raw inference. The plan suite blocks a triple, cancels a real pair preview and separately checks read-only dispatch. The modes suite checks persistence after activity recreation and restores the saved preference.

```powershell
adb shell am instrument -w -e suite multi dev.pico.assistant.check/.Probe > build/multi-42.txt
adb shell am instrument -w -e suite mixed dev.pico.assistant.check/.Probe > build/mixed.txt
adb shell am instrument -w -e suite plan dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite modes dev.pico.assistant.check/.Probe
python tests/registry_check.py
python tests/multi_score.py build/multi-42.txt tests/results/multi-42.md
python tests/multi_score.py build/mixed.txt tests/results/mixed.md --mixed
```

The English suite checks bundle identity and generation. The needle suite calls JNI directly against the entire registry, skipping the Java rule selection. The rules suite uses the actual router on twelve prompts without dispatching its decisions. The model suite checks the English tokenizer boundary and mixed prompts. The compare suite replays the same 26 requests through the actual router with fresh conversation state and no user memory or timer lookup. Neither benchmark dispatches actions. Use Python 3 with UTF-8 output for reports.

```powershell
python -X utf8 tests/collect_needle.py build/needle-only.txt > build/needle.jsonl
python -X utf8 tests/needle_score.py build/needle.jsonl > build/needle.md
python -X utf8 tests/compare_routes.py build/compare.txt > build/phone-1k.md
```

For rollback, install the same-key stock APK with `adb install -r build/Pico.apk`. Do not uninstall the main application to switch models.

## Phone smoke test

With one authorized phone connected, use the same development key for both APKs. The test checks timer inference before and after chat, records per-reply elapsed time and process PSS in KiB, reloads LFM, then submits a simulated transcript in the real activity. It does not create a timer or record audio.

```powershell
python tests/chat/build_test.py
adb install -r build/Pico.apk
adb install build/chat/Pico-lite.apk
adb shell am instrument -w dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite cancel dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite routes dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite controls dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite upgrade dev.pico.assistant.check/.Probe
adb shell am instrument -w -e suite reading dev.pico.assistant.check/.Probe > build/reading.txt
adb uninstall dev.pico.assistant.check
```

The optional second suite directly tests the action executor and intercepts the alarm dismissal before Clock receives it. If no timer is running, it creates a temporary Pico timer, checks that a mismatched duration leaves it running, then cancels it.

Legacy routes and upgrade tests encode expectations from the previous rule-based implementation and may fail on raw model decisions. The routes suite checks 26 tool proposals without dispatching them, plus chat, safety, retries and a synthetic Mirage image. It exercises SQLite inside a rolled-back transaction. A correct proposal can still require confirmation.

The controls suite checks both confirmation settings and attachment controls, then restores the previous preference. The upgrade suite checks chat and action routing and passes a generated image through the temporary camera URI, Mirage and LFM. Neither test takes a real photo.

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
