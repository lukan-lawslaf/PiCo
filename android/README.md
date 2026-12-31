# Pico for Android · 0.23

Chat and Live can open uniquely matched apps, go Home, go Back, show recent apps and scroll. The navigation controls need the Android Accessibility service. To try playback without a chat provider, enable **Tools → Phone operator → Find the track and play** and choose **Play on device**. The chosen player may use network data. The floating bar shows progress and lets you stop pending actions.

**Device actions · Chat, Live and offline** controls all three modes. Online actions also need **Allow tool proposals**. Live shows the session’s phone-action status. Voice, camera and screen sessions share the same launch tools. An active session with the Android operator connected can request another app while Pico is in the background. Android can still decline a launch.

Online chat keeps the question and displayed failure in the same provider and model’s conversation context. This applies to new failures. Earlier missing turns cannot be recovered from mixed local chat history.

The main chat keeps both sides of the conversation visible. Tap a public HTTPS link, citation or source title to open it. OpenRouter replies appear as they arrive. The activity panel shows elapsed time and actual requests and results. Expand it to review the latest run. Partial drafts and the step display stay out of saved chat history.

**Phone operator → WhatsApp → Open chats by position** lets Chat and Live open one visible conversation by number. The operator checks for a stable list and the resulting conversation view. Opening a chat may mark messages read. Live can continue with the enabled app in front after an app launch. Screen sharing is separate.

**Tools → Phone operator** adds opt-in app navigation to Gemini Live and online text chat, including Nemotron. Pick one supported app, enable the service in Android Accessibility and separately enable online access. Visible labels can contain personal information. For local use, leave online access off and choose **Open with offline controls**. See [setup, developer restrictions and test scope](../docs/phone-operator.md).

See [the 0.10 guide](../docs/pico-010.md) for action policies, the chat library, Office files, Gemini Live and Studio. See the [0.23 release](https://github.com/lukan-lawslaf/PiCo/releases/tag/v0.23) for the signed English APK, model notice and checksum.

Install **build/Pico-English.apk** for the fine-tuned model or **build/Pico.apk** for stock LFM on an ARM64 phone with Android 8 or later. This local test build is signed with a development key. Keep the key private and use the same key for upgrades. App ID is `dev.pico.assistant`.

[Welcome](../docs/intro-0.11.png) · [Home](../docs/home-0.11.png) · [Editor](../docs/editor-0.11.png) · [Reply](../docs/reply-0.11.png)

The 5.7-second welcome plays once on first launcher open. Skip or Back dismisses it. **Settings → Replay intro** reopens it. **Settings → Background** controls the three intro scenes and the 16-second idle home rotation. Selecting a thumbnail pins that scene. Eight WebP wallpapers total 1,291,670 bytes. Pico decodes the images off the UI thread and caches two full scenes. Valley is drawn locally. Android users with animations disabled or touch exploration enabled see a static welcome with Continue. The landscape and avatar textures are shared in memory. There is no bundled movie.

**Settings → Avatar** previews each companion. Tap **Use avatar** to apply it on Home and during the intro. Closing the sheet discards the preview. Original remains the default. Pico draws all five avatars in code. A background worker creates the globe, fabric and light textures for the four new avatars once per process. The picker, Home and intro share these textures. The eyes blink, follow the thinking animation and respond to speech. Earth’s moon completes an orbit in 12 seconds, passing behind the planet and then across its face. Black Hole has flowing bands of light. Ghost’s crown stays still as its fabric moves. Mystic has a woven hood and a pulsing clasp. Only Original has an orbiting star.

**Choose a photo** uses the system picker. Review the crop and tap **Use as background** to pin it on Home and in the intro. Pico stores one metadata-free 720 × 1280 WebP copy (up to 512 KiB) in private storage excluded from Android backup. The original remains untouched. The photo stays out of automatic rotation and is separate from chat attachments. **Remove saved photo** deletes the local copy.

## Changes in 0.23

Live replies use media volume and normally follow Android’s audio output. Tap **Use phone speaker** in the Live panel for a session-only speaker preference. Tap **Use automatic audio output** to return to the system route. Neither option changes the phone’s volume. Android may override routing.

With the operator connected and the phone unlocked, ask Live to open Spotify, then ask to show alarms or set an alarm for noon. Clock owns the alarm and may require confirmation. Requests that need Pico’s own UI can be reviewed through the Live notification for 45 seconds. A new accepted request can replace a waiting one.

In online chat, try “Open Chrome and search for latest watches” or “Draft hello to Alex on WhatsApp”. Check the contact, phone number and message before sending. **Settings → Gmail & shared text** offers an important unread mail search and offline review of a selected passage. Use the Android share or text selection menu to pass plain text to Pico, or paste it manually. The excerpt stays out of chat history, tool requests and speech. Pico cannot list or read your inbox.

A rejected image or PDF request with HTTP 503 can retry once after a short delay. A long provider retry delay prevents automatic retry. If the request fails, the open conversation keeps the attachment and question as a draft. Review the starting page again for PDFs.

## Live actions and web checks

**Gemini Live** has a separate review switch under Settings → Phone actions. Supported calls run automatically in a session you start, including camera and screen sessions. Turn on **Review Gemini Live actions** before starting if you want a prompt. Disable device actions to prevent calls altogether. Keep other voices and sensitive screens out of sessions. Android permissions, app pickers and final send or dial controls still apply. Live needs the connected operator to request app launches from the background.

Live permits six calls per turn. A rejected batch returns an error to Gemini and leaves the session open. A request to open a player and search for music can use one targeted Android intent. With local playback enabled, Pico also checks the player for a matching result and a separate Play control. A failed app match never silently redirects to a different player.

**Chat** offers [Exa web search and page retrieval](https://exa.ai/docs/get-started/exa-mcp) by default in online text chat. Turn it off in **Settings → Automatic web checks in chat**. The model chooses when to search. Exa receives the current question (up to 2,000 characters) or up to four public HTTPS links from that message. Avoid private or signed links. Pico sends the question and retrieved excerpts to your chat model for a separate answer with phone tools disabled. Your question, answer and sources can appear in later chat context. Automatic checks exclude attachments, chat-only retries, hands-free voice and turns that already ran a device action.

Long-press an answer and choose **Check with Exa** to request a lookup yourself, or **View web sources** to open the cited links. Exa guest access has shared limits. **Settings → Exa web search** lets you save an optional Exa key encrypted with Android Keystore or remove it. Your Exa plan and extra chat completions may incur charges. Pico never switches to a paid Google model when Exa fails.

**Google Search** stays in Studio. Long-press an answer, choose **Check with Google Search**, edit the question and tap **Search with Google**. API charges may apply. Pico requests URL context only for supplied links and checks Google's retrieval status. A listed model may still lack search access. If Google declines the request, the form keeps the model and draft. Choose another model or use **Open Google in browser** to search outside the Gemini API.

## Online mode and Live voice

1. Open **Settings → Chat model**. The default HTTPS API base is `https://openrouter.ai/api/v1` and the model is [Nemotron 3.5 Super VL free](https://openrouter.ai/nvidia/nemotron-3.5-super-vl:free). Enter a key, enable **Auto when connected**, then tap **Save settings**. An empty key field keeps an existing credential for the same API base. **Remove saved key** clears the provider settings and disables online mode.
2. Other providers need a compatible `POST /chat/completions` endpoint with Bearer authentication. Enter the base without that suffix and a chat model ID. For a text-only model without function calling, turn off **Allow tool proposals**. **Device actions** is the master switch across both routes.
3. **Double-check with Decider** is optional and OpenRouter-specific. This sends the current request and proposed arguments to [Perplexity Decider via the Decisions API](https://openrouter.ai/docs/guides/features/decisions) for an extra judgment. It consumes a second request on tool turns. A mismatch, refusal or failed check blocks the proposal.
4. Try “Explain gravity using a simple example”, followed by “Create a short PDF lesson about gravity”. Review the draft and choose where to save the file. **Activity → Save latest reply as PDF** also works offline. Exports are plain text with line wrapping and pagination.
5. With voice replies enabled, tap the waveform beside the mic, grant microphone access and tap again to start. Android listens for one turn at a time, submits the transcript automatically, speaks the reply, then reopens the mic after playback. Tap the stop icon or leave Pico to stop. Silence, errors and action reviews end the session. This requires an on-device Android 12+ recognizer, matching installed speech data and an offline TTS voice. Online speech defaults to the system language. Choose a language in Online mode for mic and speaker. Offline LFM remains English. The regular mic still creates a draft.

### Model controls in 0.12

**Settings → Chat model → Reasoning effort** offers Auto, Off, Low, Medium and High for OpenRouter. Auto explicitly enables reasoning on the Nemotron preset and leaves other models at their defaults. The other levels request [OpenRouter reasoning behavior](https://openrouter.ai/docs/guides/best-practices/reasoning-tokens). Providers may ignore or reject unsupported levels. A custom API base uses its own defaults.

**Settings → Gemini Live & Studio** loads Google's [model list](https://ai.google.dev/api/models) using the Google key. Pico filters generation methods and known model families for each feature. The catalog can change and may contain models that require a different project tier. Choose Live, Search and image reasoning separately. Available levels depend on the model. For supported 2.5 models Pico maps Low, Medium and High to 512, 2,048 and 8,192 thinking tokens. Newer models use named thinking levels. [Supported image models](https://ai.google.dev/gemini-api/docs/image-generation) offer Minimal and High, with Medium on Nano Banana 2.1 and 3. Other models retain their defaults.

Opening settings checks metadata only. Live and Studio still require a deliberate start or confirmation. After a Studio 404, choose another listed model and review the draft again. Pico never automatically retries a paid operation.

### Photos, documents and conversation

Use the camera control to take a picture, select a photo or choose a PDF. In Online mode, **Send online** sends the image and question to the displayed provider. **Use offline** keeps photos in Mirage and LFM. **Cancel** keeps the draft. Online attachments require connectivity and a model supporting image input. Each photo is re-encoded without camera metadata, up to 2,560 pixels on the long side and 3 megapixels. For a PDF up to 32 MiB, choose the first page. Pico renders up to four consecutive pages locally and sends their pixels. The reply shows the actual range. Reattach for another range. Image and document turns cannot invoke tools.

Online replies follow the user’s language, including Roman Hinglish, unless a different language is requested. The exact OpenRouter Nemotron preset uses reasoning by default and a combined budget of 8,192 output tokens including reasoning. Other endpoints use 4,096 and their own reasoning defaults. Check **Activity → Route** for the requested model, returned model if different, attachment type, prior exchanges and provider-reported reasoning token count where available. Pico does not display reasoning text. Tap **Stop response** to discard a pending result. Pico preserves earlier completed exchanges. Completed device actions remain in effect. A sent request may still be processed by the provider.

The app requests network access. With online mode disabled, inference stays local. With online mode enabled, Pico checks Android connectivity for each request. Without a validated connection, text requests use the offline route with a notice. Online attachments remain in the draft instead. A failed online request ends with an error and is never automatically retried as a phone action. Online mode remains armed when connectivity returns.

Online requests include up to 16,000 characters of typed input, up to 20 previous online exchanges bounded by 80,000 characters, and tool schemas on eligible text turns. Approved image pixels are sent once. Follow-ups use the previous question and answer, which may contain information from the image. Reattach to inspect the original pixels again. The provider receives any sensitive details you include in your words. Check provider policies and pricing before enabling this. NVIDIA's free endpoint asks users to exclude personal and confidential information. The ordinary text chat excludes raw audio, image files, document bodies after the current turn, local memory and offline chat. Online tools can return device observations, which the visible answer may include. Google Live transmits audio and explicitly shared frames separately. **Clear activity** resets both chat contexts. The key is encrypted with Android Keystore AES-GCM and bound to the exact HTTPS base. Changing providers requires entering a new key. Redirects are disabled. The build never reads a developer key.

Connected chat goes straight to the configured model. It can propose 54 tools including the original 42, document drafting, device readings, maps and email drafts. The client checks schemas, bounds, the existing negation veto, repeated changes and a six-call budget. In-app actions can return actual results for dependent steps. Actions requiring another interface end in a handoff. The offline two-call budget remains independent. See [the action policy](../docs/pico-010.md).

### Development checks

Build the helper with `python tests/chat/build_test.py` and install it on the test phone. Run `adb shell am instrument -w -e suite copilot dev.pico.assistant.check/.Probe` for synthetic speech, PDF rendering, schema rejection and key-binding checks. The opt-in `online` suite calls the saved free Nemotron preset with synthetic image, follow-up and PDF fixtures. The `online_ui` suite needs Online mode enabled on an unlocked test phone and exercises both Cancel and Send online with a synthetic worksheet. The optional `cloudpdf` suite uses an already saved OpenRouter test key for a synthetic lesson and cancels the preview. `python tests/openrouter_smoke.py` runs four synthetic requests from the computer. `python tests/cloud_usb.py --serial SERIAL` tests the Android client over USB. Add `--save` only to provision a personal device with online mode disabled. Both scripts read `OPENROUTER_API_KEY` or the ignored project `.env` file. Remove the helper with `adb uninstall dev.pico.assistant.check` after testing.

## Offline features from 0.7

- **Settings → Device actions · Chat, Live and offline** starts on and persists across launches. Switch it off to send typed and dictated input straight to LFM without tool selection or execution. Pending steps are dropped. Timers already running continue. Offline photo attachments use Mirage and LFM. The offline indicator changes to **Chat only**.
- **Settings → Review uncertain actions** controls extra review for validated retries, low scores recovered by a second pass and actions without arguments. Offline pairs still need review. A single app launch or media request with explicit arguments can run without that extra confirmation. Other validated single actions can run immediately. Memory deletion, permissions and final handoffs can still require review.
- **Camera → Camera or Gallery** works from the home shortcuts and the message field. Pick or take one photo, review the thumbnail and type a question. Send an empty question for a description, or remove the attachment with its close button. The camera writes a temporary file in Pico's private cache. Pico discards it after analysis, cancellation or removal.
- **Photo answers** use Mirage to extract the scene, objects and text. LFM2.5-350M answers the submitted question from those observations. It cannot see details Mirage missed. Only the first 1,450 characters of observations enter the image prompt. A validated extract_text tool reads OCR directly. If LFM is unavailable, Pico labels the Mirage fallback. Photo replies never become commands.

## Try it in airplane mode

1. Open Pico. Tap Message Pico, then use your keyboard’s dictation button. This route needs no microphone permission for Pico.
2. Say **Set a timer for 10 seconds**. Check the text and tap the upward arrow. The shortcuts also fill the field for review.
3. Allow notifications for background alerts. Keep Pico visible for the first test. Check the countdown, spoken confirmation and spoken expiry. The speaker icon toggles voice replies.
4. Try **stop the timer**, **what time is it?** or **check battery level**. Even a correct prediction can fall below the threshold.
5. To test Pico’s separate microphone, tap the mic and allow recording while using the app. This requires an Android 12+ on-device English recognizer. On Android 13 and later Pico checks installed English packs before listening. If the service cannot report its packs, Pico tries the phone’s English locale and other offline English variants. Keyboard dictation uses a separate service. Tap again to finish and review the transcript before sending.
6. Tap the orbiting globe to animate it, or open **Menu → Current activity** to review this session. Clearing history leaves any active timer running.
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
    L -->|ASK or invalid| C[Text response without device execution]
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
- On fallback the LFM decoder chooses among three trained labels using distinct first tokens with equal vocabulary bias. Only WORK can lead to another Needle prediction. LFM text never directly executes. ASK and rejected rewrites can generate a contextual text reply without running a tool. Inference failures are reported separately. Android dispatches the accepted function and handles app name resolution, duration checks on cancellation, permissions and confirmation dialogs.
- [Phone comparisons](tests/results/schema-comparison.md) separate raw calls from validated proposals. The original benchmark has 37 requests and 22 controls. [Additional tests](tests/results/camera.md) include camera commands. No benchmark performs real device actions.
- **Phone** supports media volume, torch, battery and selected settings screens. **Communication** asks for contact access on demand. Choose or verify a phone number before handing off a draft, chat or dial request. Sending or calling requires your action in the receiving app.
- **Notes and memory** use private framework SQLite with literal case-normalized substring search. Use “Remember my bike is blue”, “Recall bike” and “Forget bike”. Deletion needs confirmation. Clearing activity leaves saved data intact. Up to two related saved facts can enter LFM context automatically through local word matching. Avoid storing secrets.
- **Reminders** use local notifications and inexact alarms, restored on reboot. **Calendar** opens an editable one-hour draft. Use “Remind me to stretch in 10 minutes” or “Create a calendar event for dentist tomorrow at 7 pm”.
- **Take a photo** opens the Android still camera. The user operates the shutter. The attachment control offers local analysis or a reviewed online upload.
- **Vision** loads Cactus Mirage lazily. Capture or select a photo for description or OCR and a saved screenshot for screen description. Pico has no continuous screen capture. The model shares Needle's native runtime and stays loaded until process exit. OCR and descriptions can be incomplete.

## What runs locally

- Android's keyboard and speech services are separate apps. Test the actual keyboard and installed language packs offline.
- The timer tool requires an integer from 1 to 86,400 seconds. Use digits and seconds for the most direct test.
- One active timer is supported. The foreground countdown uses elapsed time. Android can delay the background notification to save power. Force-stop and reboot end timers. Voice replies and spoken expiry require an installed offline English TTS voice. While in the background, Pico uses a notification.
- Time, date, Clock alarms and app launching use Android APIs. A unique name or recognized alias can open immediately. Partial names, possible typos and ambiguous matches can show a chooser.
- Cactus LFM2.5-350M INT4 uses at most 928 formatted input tokens and 96 output tokens. Text generation uses temperature 0.1. Context can include three recent chat or tool-result pairs, up to two relevant saved facts and remaining time on Pico’s active timer. Older pairs drop first, then optional data. Oversize requests fail closed. Clearing activity resets recent turns. Offline photo attachments use a separate Mirage pipeline.
- The LFM library needs ARM64 FP16 and dot product instructions. The worker releases the model when Pico stops or after 60 seconds of chat inactivity. The signed APK stores 148 uncompressed, page-aligned tensors so Cactus can map them directly. Only small config and tokenizer files are copied to app storage.
- Needle 3 uses the Cactus runtime pinned in `setup_needle.py`. LFM uses Cactus v1.14 pinned in `setup_lfm.py` for its flat INT4 bundle. They have different C interfaces and are linked separately. The LFM build excludes telemetry and cloud transport. The full APK includes both engine licenses. Check the [LiquidAI model terms](https://huggingface.co/LiquidAI/LFM2.5-350M) before redistribution.
- The “Open Camera” app command launches the camera app. Use the **+** button inside Pico to attach a photo. Live voice has no wake word or background listening.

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

The separate `0.23-english-chat` build uses the merged Pico English LoRA in the existing Cactus v1.14 runtime. It keeps the same app ID and uses version code 24. In-place updates require the same signing key as the installed app. The default build continues to use the stock INT4 weights. Each build has one LFM bundle. The signed bundle digest selects the metadata cache so that changing models never reuses a different tokenizer.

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
adb shell am instrument -w -e suite avatars dev.pico.assistant.check/.Probe > build/avatars.txt
adb shell am instrument -w -e suite reading dev.pico.assistant.check/.Probe > build/reading.txt
adb uninstall dev.pico.assistant.check
```

The optional second suite directly tests the action executor and intercepts the alarm dismissal before Clock receives it. If no timer is running, it creates a temporary Pico timer, checks that a mismatched duration leaves it running, then cancels it.

Legacy routes and upgrade tests encode expectations from the previous rule-based implementation and may fail on raw model decisions. The routes suite checks 26 tool proposals without dispatching them, plus chat, safety, retries and a synthetic Mirage image. It exercises SQLite inside a rolled-back transaction. A correct proposal can still require confirmation.

The controls suite checks both confirmation settings and attachment controls, then restores the previous preference. The upgrade suite checks chat and action routing and passes a generated image through the temporary camera URI, Mirage and LFM. Neither test takes a real photo.

The avatars suite checks blinking and body movement separately for each new companion. It also tests one complete lunar orbit, the stationary crown of Ghost and the absence of a shared star trail. Add `-e motion yes` for 24 fps samples of the avatar canvas. It checks that previews leave Home unchanged until you apply a selection, then restores your saved choice.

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
