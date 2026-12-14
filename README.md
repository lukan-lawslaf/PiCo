# Pico

An offline assistant with a pixel-art companion for Android and a Python prototype for desktop.

**[Download Pico 0.2 for Android](https://github.com/lukan-lawslaf/PiCo/releases/download/v0.2/Pico.apk)** · [Release notes and checksum](https://github.com/lukan-lawslaf/PiCo/releases/tag/v0.2) · [Build instructions](android/README.md)

<img src="docs/home.png" alt="Pico hovering above a mountain lake, with voice and keyboard controls" width="280"> <img src="docs/countdown.png" alt="A countdown ring around Pico during a timer" width="280">

## Try it on a phone

1. Download `Pico.apk` on an ARM64 device running Android 8 or newer. Open the file in Downloads and follow the install prompt. This is a development build.
2. Tap the keyboard button beside the gold mic. Use keyboard dictation or type **10 second ka timer lagao**. Review the text and tap Send.
3. Keep Pico open for the spoken countdown alert. Allow notifications if you also want background alerts. Android may delay them.

The gold mic uses Android's on-device English recognizer on supported Android 12+ phones. Offline keyboard dictation and spoken replies depend on the language packs installed on the phone. Pico itself has no Internet permission.

## What works today

| Feature | Android 0.2 | Windows x64 prototype |
| --- | --- | --- |
| Timers | English and Hindi duration parsing, Needle 3 validation, countdown and cancellation | Needle 3 with local timer tools |
| Voice | Keyboard dictation, on-device speech recognition and Android TTS | Experimental Whistle and sanoTTS push-to-talk |
| Other actions | Clock alarms, app launching, date and time | Text chat with LiquidAI LFM2.5-350M through llama.cpp |

Android supports one active timer. General chat, vision and continuous listening are future work on mobile. The Android build was tested on an Android 16 emulator. Physical phone audio testing is pending.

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

The [Android directory](android/) contains the Java app, JNI bridge, test cases and build scripts. The APK bundles Needle 3 and its [Cactus license](android/app/src/main/assets/cactus-license.txt). The setup scripts fetch the required model files for source builds. Local caches, recordings, virtual environments and signing keys stay out of Git.
