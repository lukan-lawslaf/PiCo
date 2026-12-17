# Pico

Pico is an offline-first Android assistant. The **0.8 development build** adds optional online chat and phone actions with your own provider key, foreground Live voice and PDF export. It starts offline. [Setup, privacy and limitations](android/README.md#online-mode-and-live-voice)

**[Download Pico 0.8 for Android · 299.6 MB](https://github.com/lukan-lawslaf/PiCo/releases/download/v0.8/Pico-English.apk)** · [Release notes and SHA-256](https://github.com/lukan-lawslaf/PiCo/releases/tag/v0.8) · [Architecture](#how-pico-routes-a-request) · [42 tools](#what-you-can-ask) · [Windows prototype](#windows-prototype)

## What's new in 0.8

- **Offline** runs the fine-tuned English LFM, Needle 3 and Mirage on your phone. [Training and evaluation](training/final/README.md)
- **Online mode** lets you choose an OpenAI-compatible HTTPS provider and model. Bring your own key in Settings. Online mode starts off. Every online action needs your approval.
- **Live voice** listens again after the spoken reply finishes. Stay in Pico and tap Stop live to end the session.
- **PDF export** saves the latest reply from Activity. Online models with native tool support can also draft a document for review.

The screenshots below show the earlier [0.6 release](https://github.com/lukan-lawslaf/PiCo/releases/tag/v0.6).

<p align="center">
  <img src="docs/home-0.6.png" alt="Pico's star and orbit above a mountain lake, with voice and keyboard controls" width="40%">
  <img src="docs/reply-0.6.png" alt="A six-line reply on the home screen with Pico lower over the lake" width="40%">
</p>

### Reading replies

The orbiting globe moves down as a reply grows. A soft shade follows the text so it stays readable over the sunset. Scroll long answers in place, then open **Activity → Route** to see how Pico chose a tool. Android Canvas draws the companion and reuses a cached ASCII texture.

[Long response test](docs/overflow-0.6.png) · [Activity view](docs/activity-0.6.png) · [UI test source](android/tests/chat/app/src/main/java/ReadingCheck.java)

### Try it on Android

1. Install the development-signed [0.8 APK](https://github.com/lukan-lawslaf/PiCo/releases/download/v0.8/Pico-English.apk) on a compatible ARM64 phone running Android 8 or later, or [build it from source](android/README.md#build-from-source). Local chat requires ARM64 FP16 and dot product instructions.
2. In airplane mode, tap the keyboard and type or dictate **Set a timer for 10 seconds**. Review the text, tap Send and confirm if prompted.
3. Ask **How much time is left?** or tap **Tools** for editable examples. Enable notifications for background alerts.

The gold mic uses Android's on-device English recognizer on supported Android 12+ phones. Your keyboard and speech services manage their own language packs. Check them in airplane mode before relying on offline speech.

## How Pico routes a request

The diagram describes text and speech in the **0.8 English development build**. Attached photos go directly to the local vision pipeline in either mode.

```mermaid
flowchart TD
    I["Type, dictate or speak in Live voice"] --> NET{"Online mode enabled and connected?"}
    NET -->|No| E{"Local actions enabled?"}
    NET -->|Yes| CLOUD["Configured chat model · text only"]
    CLOUD -->|Chat| O
    CLOUD -->|Tool proposal| VALID["Check schema, argument limits and action count"]
    VALID -->|Pass| SECOND{"Optional OpenRouter Decider check"}
    SECOND -->|Off or allowed| C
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
    L -->|ASK| Q["Ask for clarification"]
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

[Phone comparison](android/tests/results/registry-check.md) · [Earlier schema tests](android/tests/results/schema-comparison.md). Turn off **Settings → Device actions · Needle offline** for direct LFM chat. When enabled, two approved rules narrow explicit app-opening and dialing requests to one tool. Needle supplies the arguments. Standalone calls to those two functions require an original rule match. Other proposals must agree across both tool orders on names, order and typed arguments. Activity → Route identifies the rule or the two scores. Pico rejects predictions longer than two calls. The model can miss part of a longer request. Review the proposed pair before continuing.

The [router](android/app/src/main/java/dev/pico/assistant/Router.java) uses the same inclusive threshold on both attempts. [Java validation](android/app/src/main/java/dev/pico/assistant/ToolCall.java) checks the model's arguments against the registry and the original words. It can reject calls and cannot choose a substitute function. Generated chat text never runs as a command.

[Architecture and model details](android/README.md#routing-and-tools) · [Earlier 0.6 walkthrough](docs/inside-pico.html) (open the HTML file locally)

## What you can ask

The app's Tools panel shows selected tested examples. The table describes all 42 registered functions. Some examples below are unreliable. See the [current comparison](android/tests/results/registry-check.md) and [previous Needle-only results](android/tests/results/multi-summary.md).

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

The [0.8 phone checks](android/tests/results/README.md) cover cloud proposals, encrypted credentials, offline mode switching, simulated speech turns and six-page PDF rendering. Real microphone accuracy, audible playback and the final PDF review on an unlocked phone still need testing.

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
