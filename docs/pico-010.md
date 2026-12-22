# Pico 0.10 on Android

This development build keeps Pico’s local English models and adds two independent online routes. It upgrades the existing install. Use the same signing key. No provider credential is bundled in the APK.

## Choose how to talk

| Control | Behavior | Data sent |
| --- | --- | --- |
| Message Pico or the gold mic | Type or dictate a draft, then send | Auto routes the text when connected. Ordinary dictation uses Android's on-device recognizer. |
| Hands-free voice | Foreground, turn-by-turn conversation using Android speech and TTS | Same text route as typing, no raw microphone stream in chat requests |
| Gemini Live | Start a separate Google session with native audio. Choose voice, rear camera or screen. | Microphone PCM, optional images at most once a second, and limited action results |
| Studio | Manually review a grounded search, image creation or image edit | Query or prompt, and a selected image for edits, go to Google after confirmation |
| Camera icon | Camera, gallery, PDF or Office/text picker | Review before sending. Photos can stay offline. The online attachment turn has no action tools. |

Tap the top mode label to configure a compatible HTTPS provider, key and model. Auto requires a saved key and opt-in. When Android validates an internet connection, text goes to the selected provider. Without validated connectivity, subsequent text uses the offline stack. Disabling Auto pins the ordinary assistant to local processing. A server error stops a request. No action is replayed on another model. Gemini Live and Studio are separate explicitly launched online experiences.

Online answers can match the user’s language, including Hinglish. Configure the on-device voice language separately. The local fine-tuned LFM remains English with a 1,024-token window. The OpenRouter Nemotron preset requests reasoning and allows 8,192 output tokens, including reasoning. The stored online context is at most 20 exchanges or 80,000 characters. Custom providers may impose lower limits.

## Phone actions

Use **Settings → Device actions** and the provider’s **Allow tool proposals** switch. Pico’s cloud catalog has 52 functions. The offline catalog remains at 42. No new rules select a function from the user's phrasing.

1. The online model selects a function and arguments. The app checks the vocabulary, schema, types, ranges, repetition and remaining budget. The existing negation and conditional veto applies to ordinary online text proposals. Optional Decider review sends a proposal and the request to a second model.
2. Android executes eligible steps with a foreground check and any required review. Observations return to the model. For example, “Check the date and time, then save both to a note” can use three functions across multiple responses.
3. The six-call limit applies to one online request. A batch can contain several independent readings. A picker, app launch or external draft is a terminal handoff. The app cannot guarantee completion in another app. A failure or cancellation leaves any completed changes in place.
4. Open the history icon and tap **Route** for the most recent trace. A final summary is model-generated. Inspect the trace for individual execution results.

| Setting | Effect |
| --- | --- |
| Review every online step | Require review even for ordinary checks |
| Extra online reviews, on by default | Keep additional checks for launches, media, maps, flashlight and volume. With both review switches off, the extra checks are relaxed for supported handoffs and media volume up to 65%. |
| Always reviewed | Sensitive handoffs, timer cancellation, high volume, and changes during Gemini screen or camera sharing |
| Offline review | The existing setting covers uncertain local calls. Local pairs require review. Needle’s score gate remains 75%. |

Phone observations include date, time, timer status, battery, volume, storage, network category, power saver and Pico brightness. The result loop also supports setting or canceling the timer, creating a note, setting media volume and changing the Pico window brightness. Notes return only success or failure. Reading contacts or saved notes is a reviewed local interaction. This build does not automatically send a message, place calls, purchase items, type passwords, or use unrestricted UI taps. A model cannot grant an Android permission.

## Live and Studio setup

Enter your own Google API key in **Settings → Gemini Live & Studio**. It is encrypted with Android Keystore under a separate alias. The default is [Gemini 4 Live](https://aistudio.google.com/docs/models/gemini-4-live). Model listing proves discovery, not quota or billing eligibility. Live sessions use the fixed Google WebSocket endpoint. Google may charge for audio or video. Studio’s [search](https://aistudio.google.com/docs/google-search) and [image](https://aistudio.google.com/docs/models/gemini-3.1-flash-lite-image) actions are manual and may require billing. No fallback to an alternative paid model is automatic.

Choose **Gemini Live → Screen and voice** and start the session yourself. Allow microphone and notification access, then pick the app or screen in Android. Prefer single-app sharing. Avoid sharing private information or secrets. Return to Pico for reviews. Mute, pause sharing or stop from the panel. The foreground notification also provides mute and stop. Sessions end at ten minutes, on screen off, on connection loss or when capture is revoked. The transcript is temporary. Live uses a subset of supported commands, separate from the chat model and Decider. Actions that require the Android interface can require returning to Pico. See [Android screen capture](https://developer.android.com/media/grow/media-projection) and [Google Play's AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491).

## Chats and files

- **Chats** opens local history. Search text, pin, rename, assign projects or delete. **New chat** clears current model context. **Settings → Save chats on this phone** controls future saves. Use **Clear saved chats** to remove existing records. Local chat SQLite uses the Android app sandbox. Only credentials have separate Keystore encryption. Backups are disabled.
- Each conversation retains at most 60 display entries and 100,000 characters. Model history restores only for a matching provider URL and model. Original image pixels and Office bodies are excluded from subsequent model messages. An answer could still quote a document or device observation. Conversation history is not synced across devices.
- Long-press a reply to copy, share, read aloud, export or edit the previous question. Eligible retries use chat-only mode. Personalization is a short, user-written style preference for online chat.
- Office import extracts text, table cells, slide text and cached values. Up to 16,000 characters are previewed. Limits are 16 MiB input, 32 MiB expanded and 512 ZIP entries. Only send files you are permitted to share. Office export uses simple editable layouts. It does not preserve complex formatting, charts, formulas or slide animations. PDF input renders up to four pages per request. PDF export can paginate longer answers.

## Engineering notes

The app uses Java for Android lifecycle, audio, permission gates, UI and storage. Cactus C++ performs local inference with memory-mapped weights. The two independent Needle engines can evaluate warm normal and reversed registries concurrently after a verified full-registry match. The first pass still incurs model initialization. LFM caches the verified metadata location and reuses encoded prompt bytes. A Rust rewrite would leave model weights and network waits unchanged. Revisit native code only after profiling a particular bottleneck.

The build downloads pinned SHA-256-verified Java-WebSocket and SLF4J jars into the ignored build cache for the first build. Their licenses are packaged in the app. Run the [Android build instructions](../android/README.md#build-from-source) and see [verification](../android/tests/results/README.md). The [Copilot comparison](copilot-android-audit.md) records the pre-upgrade gaps. Microsoft tenant access, cloud history sync, Microsoft Graph, full Office editing and hosted sharing remain outside this build.
