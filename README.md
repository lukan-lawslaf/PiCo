# Pico

Pico is an offline-first Android assistant. The **0.23 Android build** runs English chat, photo analysis and 42 phone tools locally. It adds an opt-in [phone operator](docs/phone-operator.md) for selected apps. With your own chat API key, you can enable multilingual chat, 54 standard online functions, four browsing controls, scoped WhatsApp navigation, a direct Instagram Reels link and automatic web checks through Exa. [Current capabilities and proposed next steps](#where-pico-stands) · [Evidence and limits](android/tests/results/README.md) · [Android guide](android/README.md)

**[Download Pico 0.23 for Android · 301.2 MB](https://github.com/lukan-lawslaf/PiCo/releases/download/v0.23/Pico-English.apk)** · [Release notes and SHA-256](https://github.com/lukan-lawslaf/PiCo/releases/tag/v0.23) · [Architecture](#how-pico-routes-a-request) · [42 tools](#what-you-can-ask) · [Windows prototype](#windows-prototype)

## Where Pico stands

**New in 0.23** · Live can request alarms and Settings while another app is in front with the phone operator connected. Use the phone speaker button in Live or ask to switch audio output. Online Chat can request a Chrome search or a WhatsApp draft. Use **Settings → Gmail & shared text** to review an excerpt locally. [Changes and limits](docs/release-0.23.md)

**In 0.22** · Ordinary launches and playback run without Pico’s extra review prompt. Chat and Live can go Home, go Back, show recent apps and scroll. Enable **Tools → Phone operator → Find the track and play** to let Pico check visible results, select one matching track and press Play on the phone. [Supported players and limits](docs/phone-operator.md)

**In 0.21** · Online chat keeps failed requests with their outcomes for follow-up questions. Chat and Gemini Live can request music from a named player and then open a different app. [Phone actions and verification](docs/phone-operator.md)

**Chat in 0.20** shows your messages alongside Pico's replies. You can follow step results as they arrive, expand recent activity and tap citations or public HTTPS links. These examples use synthetic content on an offline emulator.

<p>
  <img src="docs/progress-0.20.png" alt="Pico showing a submitted question and activity while work is in progress" width="30%">
  <img src="docs/links-0.20.png" alt="Completed reply with tappable citations and source title" width="30%">
  <img src="docs/thread-0.20.png" alt="Reopened chat with a follow-up question and both answers" width="30%">
</p>

The development-signed APK includes the local models, searchable chats and projects, Office file support, Gemini Live and Studio. You can also [build from source](android/README.md#build-from-source).

**Live actions and web checks.** Gemini Live runs supported actions automatically by default. Turn on **Settings → Review Gemini Live actions** to review them first. In online text chat the model can request a web check. Pico sends your current question or its public links to Exa and sends retrieved excerpts to your chat provider. Disable this in **Settings → Automatic web checks in chat**. Google Search remains available in Studio and can incur charges. [Controls and limits](android/README.md#live-actions-and-web-checks)

**What has been tested?** For 0.23, synthetic CMF checks covered Gemini Live tool selection, Nemotron navigation requests and offline follow-ups. Emulator tests covered speaker preference, duplicate actions, Clock intents and attachment recovery. On a CMF Phone 2 Pro, the 0.22 local player started test audio in Spotify, YouTube Music and YouTube. Android reported sustained playback in each app. These checks bypassed voice recognition and model selection. All 14 emulator runs passed. See the [versioned test record](android/tests/results/README.md) for earlier provider checks and remaining limits.

### Proposed next steps

1. **Measure action reliability.** Repeat the [offline routing comparison](android/tests/results/registry-check.md) on new requests and ordinary conversation. Record model predictions, accepted proposals and completed Android actions separately.
2. **Improve first response time.** Profile cold startup, warm replies and memory on the current build, then repeat on a second ARM64 phone.
3. **Test interrupted sessions.** Verify voice, camera, screen sharing and Studio with a real provider. Check permission denial, disconnection and cancellation, including whether an interrupted request can repeat an action.
4. **Expand device coverage.** Repeat upgrade, offline and playback tests across Android versions and player configurations.

## Core features

- **Offline** runs the fine-tuned English LFM, Needle 3 and Mirage on your phone. [Training and evaluation](training/final/README.md)
- **Online mode** lets you choose an OpenAI-compatible HTTPS provider and model. Bring your own key in Settings. Online mode starts off. Routine online actions can run automatically with a six-step budget. Sensitive steps remain reviewed.
- **Hands-free voice** listens again after the spoken reply finishes. Stay in Pico and tap the stop icon to end the session. Gemini Live is a separate, manually started Google session.
- **PDF export** saves the latest reply from Activity. Online models with native tool support can also draft a document for review.

### The new home screen

**Settings → Avatar** lets you preview Original, Black Hole, Earth, Ghost and Mystic. Tap **Use avatar** to save your choice for Home and the intro. The moon circles Earth, light flows around Black Hole, Ghost’s hem ripples and Mystic’s clasp glows. Original keeps its orbiting star.

**Settings → Background** lets you pin Valley, Pixel, Dither, ASCII, Halftone, Motion Blur, Stonehenge, Loki or Eclipse. Turn on **Rotate scenes** to cycle through the collection during the intro and while Home is idle. Rotation pauses while you type or read.

Select **Choose a photo** to preview your own image. Pico keeps one compressed copy on this phone and excludes it from rotation. You can replace or remove the copy without changing the original.

<p>
  <img src="docs/backgrounds-0.13.png" alt="Background collection and photo picker" width="30%">
  <img src="docs/pixel-0.15.png" alt="Black Hole with a pixel art sunset on Home" width="30%">
  <img src="docs/earth-0.15.png" alt="Earth over dithered clouds on Home" width="30%">
</p>

<p>
  <img src="docs/settings-0.17.png" alt="Settings for chat web checks, appearance and Live review" width="23%">
  <img src="docs/avatars-0.16.png" alt="Avatar picker with Earth selected" width="23%">
  <img src="docs/tools-0.12.png" alt="Searchable examples for phone actions" width="23%">
  <img src="docs/live-0.12.png" alt="Live session choices and disclosure" width="23%">
</p>

**Settings → Chat model** includes reasoning effort for OpenRouter. **Gemini Live & Studio** checks the [Google model catalog](https://ai.google.dev/api/models) for your key. Pick separate models for Live, Search and images. Google can still limit a listed model by project or quota. If a request fails, Studio keeps the draft for review.

The first launch plays a short, skippable welcome. Open **Settings → Replay intro** to see it again. Tap **+** for attachments, the mic to dictate a draft or the waveform to talk hands-free. The separate **Live** tab opens Gemini Live. Use the pencil button for a new chat.

<p align="center">
  <img src="docs/intro-0.11.png" alt="Meet Pico welcome over the printed landscape" width="30%">
  <img src="docs/home-0.11.png" alt="Home with the greeting, message field and navigation" width="30%">
  <img src="docs/editor-0.11.png" alt="Full-width draft with controls below the text" width="30%">
</p>

### Reading replies

The orbiting globe moves down as a reply grows. A soft shade follows the text so it stays readable over the sunset. Scroll long answers in place, then open **Menu → Current activity → Route** to see how Pico chose a tool. Android Canvas draws the companion and reuses a cached ASCII texture.

[Reply preview](docs/reply-0.11.png) · [Device checks](android/tests/results/README.md) · [UI test source](android/tests/chat/app/src/main/java/ReadingCheck.java)

### Try it on Android

1. Install the development-signed [0.23 APK](https://github.com/lukan-lawslaf/PiCo/releases/download/v0.23/Pico-English.apk) on a compatible ARM64 phone running Android 8 or later, or [build it from source](android/README.md#build-from-source). Local chat requires ARM64 FP16 and dot product instructions.
2. In airplane mode, tap the keyboard and type or dictate **Set a timer for 10 seconds**. Review the text, tap Send and confirm if prompted.
3. Ask **How much time is left?** or tap **Tools** for editable examples. Enable notifications for background alerts.

The microphone uses Android's on-device speech recognizer on supported Android 12+ phones. Your keyboard and speech services manage their own language packs. Check them in airplane mode before relying on offline speech.

## How Pico routes a request

This overview shows how Pico routes chat requests. For launch checks, local playback and cross-app navigation, see the [phone operator guide](docs/phone-operator.md).

```mermaid
flowchart TD
    I["Type, dictate or speak in Live voice"] --> NET{"Online mode enabled and connected?"}
    NET -->|No| E{"Local actions enabled?"}
    NET -->|Yes| CLOUD["Configured chat model · multilingual"]
    FILE["Photo or PDF"] --> REVIEW{"Review upload"}
    REVIEW -->|Approved and connected| VL["Image pixels or PDF page images · tools disabled"] --> O
    REVIEW -->|Photo kept offline| MIR["Mirage → English LFM"] --> O
    REVIEW -->|Cancel| DRAFT["Keep draft"]
    CLOUD -->|Chat| O
    CLOUD -->|Optional first step for text| WEB["Exa search or page read"] --> SYNTH["Chat model without tools · append sources"] --> O
    CLOUD -->|Opt-in| OP["Phone operator · selected app or WhatsApp positions"]
    GL -->|Opt-in| OP
    OP --> OBS["Refresh controls and report visible changes"]
    CLOUD -->|Tool proposal| VALID["Check schema, argument limits and action count"]
    VALID -->|Pass| SECOND{"Optional OpenRouter Decider check"}
    SECOND -->|Off or allowed| POLICY{"Automatic or approved?"}
    POLICY -->|Yes| EXEC{"Result available?"}
    POLICY -->|Declined| X
    EXEC -->|Inline| RESULT["Actual Android observation · up to six calls"] --> CLOUD
    EXEC -->|Handoff| V
    GL["Start Gemini Live · separate Google key"] --> MEDIA["Mic with optional camera or Android screen consent"]
    MEDIA --> LIVE["Gemini native voice and captions"]
    LIVE -->|Supported functions| GV["Validate · optional Live review"]
    GV -->|Permitted| GR["Android result or handoff status"] --> LIVE
    SECOND -->|Blocked or failed| X
    VALID -->|Fail| X
    E -->|Off| H["Direct LFM chat · no tool execution"] --> O
    E -->|On| P{"App launch or dial rule?"}
    P -->|Match| N["Needle 3 · one selected tool"]
    P -->|Other| M["Needle 3 · 42 tools"]
    M --> B["Verify valid proposals with reversed tool order"]
    B --> G
    N --> G{"Valid and at least one score ≥ 75%?"}
    G -->|One without review| V["Check permissions"]
    G -->|Two or review enabled| C
    G -->|More than two| Q
    G -->|Otherwise| L["Pico English LFM · 1024 tokens"]
    D["Related facts, recent turns, active timer"] --> L
    L -->|CHAT| O["Display reply and optionally speak"]
    L -->|ASK| Q["Respond without running a tool"]
    L -->|WORK| R["Rewrite once and repeat rule check with fresh Needle"]
    R -->|Verified single without review| V
    R -->|Batch or review enabled| C{"Confirm proposed action?"}
    R -->|No usable match| Q
    C -->|Yes| V
    C -->|No| X["Stop without acting"]
    V -->|Allowed| A["Android APIs · SQLite · Mirage · PDF picker"]
    V -->|Missing details or permission| Q
    A -->|Actual result or handoff| O
    Q --> O
    classDef model fill:#212346,stroke:#a5aeff,color:#ffffff
    classDef output fill:#123330,stroke:#7ce9c2,color:#ffffff
    class N,L,R,CLOUD model
    class A,O output
```

[Phone comparison](android/tests/results/registry-check.md) · [Earlier schema tests](android/tests/results/schema-comparison.md). Turn off **Settings → Device actions · Chat, Live and offline** for direct LFM chat. When enabled, two approved rules narrow explicit app-opening and dialing requests to one tool. Needle supplies the arguments. Standalone calls to those two functions require an original rule match. Other proposals must agree across both tool orders on names, order and typed arguments. Activity → Route identifies the rule or the two scores. Pico rejects predictions longer than two calls. The model can miss part of a longer request. Review the proposed pair before continuing.

The [router](android/app/src/main/java/dev/pico/assistant/Router.java) uses the same inclusive threshold on both attempts. [Java validation](android/app/src/main/java/dev/pico/assistant/ToolCall.java) checks the model's arguments against the registry and the original words. It can reject calls and cannot choose a substitute function. Generated chat text never runs as a command.

[Architecture and model details](android/README.md#routing-and-tools) · [Earlier 0.6 walkthrough](docs/inside-pico.html) (open the HTML file locally)

## What you can ask

The app's Tools panel shows selected tested examples. The table describes the 42 offline functions. The [online catalog](android/app/src/main/java/dev/pico/assistant/CloudTools.java) includes those 42 plus twelve more for device readings, browser searches, Gmail review, maps, email drafts and documents. A registered function can still be missed or misidentified. See the [registry comparison](android/tests/results/registry-check.md) and [previous Needle-only results](android/tests/results/multi-summary.md).

| Area | Tools | Example |
| --- | --- | --- |
| Time · 7 | Start, check or cancel a timer, set or dismiss an alarm, get the time or date | “Cancel my 7 AM alarm” |
| Device · 5 | Launch apps, change media volume, toggle the flashlight, check battery, open settings | “Set volume to 42 percent” |
| Communication · 4 | Find a contact, draft a text, open a WhatsApp chat or open the dialer | “Draft a message to Sam saying hello” |
| Productivity · 4 | Save and search notes, schedule reminders, draft calendar events | “Remind me to stretch in 10 minutes” |
| Vision · 4 | Open the camera to take a photo, describe a selected image or screenshot, extract text | “Describe my screen” |
| Photos and files · 5 | Create an album, move or trash selected photos, search filenames, capture Pico’s own window | “Create an album called Weekend” |
| Media and web · 4 | Search for music, control music, open websites, read text aloud | “Pause the music” |
| More controls · 4 | Pico brightness and accent, relative brightness or volume, settings controls | “Set brightness to 50 percent” |
| Communication handoffs · 2 | Review an SMS draft or open a blank dialer for emergency use | “Send Sam a message saying hello” |
| Memory · 3 | Remember, recall or forget a fact | “Remember my bike is blue” |

Pico supports one active timer. You select the screenshot for analysis and complete calls, messages and calendar edits in the receiving app. Notes, reminders and saved facts live in private SQLite storage. The small chat model can make factual mistakes.

[Tool definitions](android/app/src/main/assets/tools.json) · [Phone test instructions](android/README.md#phone-smoke-test)

## On-device checks

The [0.8 phone checks](android/tests/results/README.md) cover cloud proposals, encrypted credentials, offline mode switching, two audible live voice replies with automatic microphone restart, and PDF review, saving and rendering. Tap **Stop live** to end a session. Saying those words sends a chat message.

On a CMF Phone 2 Pro, the 0.6 development APK measured **298.5 MB**. Four process memory samples during local chat ranged from **366 to 369 MiB PSS**. These are snapshots of the whole app. Peak memory and other workloads can differ.

The 0.6 UI test showed a six-line reply, scrolled an 85-line sample to the end and reset the next reply to the top. A separate test checked a local chat reply, the Tools panel and battery reporting. The screenshots above use synthetic text.

## Windows prototype

Use Python 3.11 and run the following in PowerShell from the repository root. The setup step downloads models and runtime files.

```powershell
py -3.11 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe setup_models.py
.\.venv\Scripts\python.exe main.py
```

For voice testing, install the optional dependencies and download the speech models once.

```powershell
.\.venv\Scripts\python.exe -m pip install -r requirements-voice.txt
.\.venv\Scripts\python.exe setup_voice.py
.\.venv\Scripts\python.exe voice.py
```

Run `test_ram.py` to measure memory use. Desktop timers stop when the process exits.

## Source and model files

The [Android project](android/) includes Java, native C++ bridges, test cases and build scripts. The setup scripts download Needle 3, LFM2.5-350M INT4 and Mirage for the full build. Model weights, APKs, recordings, signing keys and caches stay out of Git. See [runtime and model terms](android/README.md#what-runs-locally).
