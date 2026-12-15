# Pico

An offline Android assistant that can start a timer, find a note or read a screenshot. Pico runs its models on your phone. The app has no Internet permission.

**[Download Pico 0.6 for Android](https://github.com/lukan-lawslaf/PiCo/releases/download/v0.6/Pico.apk)** · [Release notes and SHA-256](https://github.com/lukan-lawslaf/PiCo/releases/tag/v0.6) · [Architecture](#how-pico-routes-a-request) · [26 tools](#what-you-can-ask) · [Windows prototype](#windows-prototype)

<p align="center">
  <img src="docs/home-0.6.png" alt="Pico's star and orbit above a mountain lake, with voice and keyboard controls" width="40%">
  <img src="docs/reply-0.6.png" alt="A six-line reply on the home screen with Pico lower over the lake" width="40%">
</p>

## What's new in 0.6

The orbiting globe moves down as a reply grows. A soft shade follows the text so it stays readable over the sunset. Scroll long answers in place, then open **Activity → Route** to see how Pico chose a tool. Android Canvas draws the companion and reuses a cached ASCII texture.

[Long response test](docs/overflow-0.6.png) · [Activity view](docs/activity-0.6.png) · [UI test source](android/tests/chat/app/src/main/java/ReadingCheck.java)

### Try it on Android

1. Install the development-signed [0.6 APK](https://github.com/lukan-lawslaf/PiCo/releases/download/v0.6/Pico.apk) on a compatible ARM64 phone running Android 8 or later, or [build it from source](android/README.md#build-from-source). Local chat requires ARM64 FP16 and dot product instructions.
2. In airplane mode, tap the keyboard and type or dictate **10 second ka timer lagao**. Review the text, tap Send and confirm if prompted.
3. Ask **How much time is left?** or tap **Tools** for editable examples. Enable notifications for background alerts.

The gold mic uses Android's on-device English recognizer on supported Android 12+ phones. Your keyboard and speech services manage their own language packs. Check them in airplane mode before relying on offline speech.

## How Pico routes a request

```mermaid
flowchart TD
    I["Type or dictate, review and send"] --> N["Needle 3 · 26 tools"]
    N --> G{"One confident call matches the request?"}
    G -->|Yes| V["Check arguments and permissions"]
    G -->|Uncertain or empty| L["LFM2.5-350M · local fallback"]
    G -->|Blocked request| Q["Ask for clarification"]
    L -->|Conversation| O["Display reply and optionally speak"]
    L -->|Missing details| Q
    L -->|Rewrite| R["Retry Needle once"]
    R -->|Verified| V
    R -->|Needs review| C{"Confirm proposed action?"}
    R -->|No usable match| Q
    C -->|Yes| V
    C -->|No| X["Stop without acting"]
    V -->|Allowed| A["Android APIs · SQLite · Mirage"]
    V -->|Missing details or permission| Q
    A -->|Actual result or handoff| O
    Q --> O
    classDef model fill:#212346,stroke:#a5aeff,color:#ffffff
    classDef output fill:#123330,stroke:#7ce9c2,color:#ffffff
    class N,L,R model
    class A,O output
```

**Example** · In a [CMF routing test](android/tests/chat/cmf-0.5.txt), Needle returned an empty list for “10 second ka timer lagao”. After a rewrite, Needle proposed `set_timer` with a score of 0.97. Pico checked the duration against the original words. The test stopped at the proposal.

The [router](android/app/src/main/java/dev/pico/assistant/Router.java) allows at most one retry. A score of 0.70 alone is insufficient. [Java validation](android/app/src/main/java/dev/pico/assistant/ToolCall.java) checks the tool and its arguments independently. Generated chat text never runs as a command.

[Architecture and model details](android/README.md#routing-and-tools) · [Interactive walkthrough](docs/inside-pico.html) (open the HTML file locally)

## What you can ask

| Area | Tools | Example |
| --- | --- | --- |
| Time · 7 | Start, check or cancel a timer, set or dismiss an alarm, get the time or date | “Cancel my 7 AM alarm” |
| Device · 5 | Launch apps, change media volume, toggle the flashlight, check battery, open settings | “Set volume to 42 percent” |
| Communication · 4 | Find a contact, draft a text, open a WhatsApp chat or open the dialer | “Draft a message to Sam saying hello” |
| Productivity · 4 | Save and search notes, schedule reminders, draft calendar events | “Remind me to stretch in 10 minutes” |
| Vision · 3 | Describe a selected image or screenshot, extract text | “Describe my screen” |
| Memory · 3 | Remember, recall or forget a fact | “Remember my bike is blue” |

Pico supports one active timer. You select the screenshot for analysis and complete calls, messages and calendar edits in the receiving app. Notes, reminders and saved facts live in private SQLite storage. The small chat model can make factual mistakes.

[Tool definitions](android/app/src/main/assets/tools.json) · [Phone test instructions](android/README.md#phone-smoke-test)

## On-device checks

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
