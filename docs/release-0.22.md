## Pico 0.22 for Android

[Download Pico-English.apk](https://github.com/lukan-lawslaf/PiCo/releases/download/v0.22/Pico-English.apk) · 301.2 MB · Android 8 or later · ARM64 with FP16 and dot product support

This development-signed build includes the local models. Online features use your own provider accounts. An in-place update requires the same signing key as your installed version.

### Phone control and playback

- Chat and Gemini Live can launch apps and request Home, Back, Recents and scrolling. Ordinary launches and playback skip the extra confirmation prompt. You can still turn on review for Chat or Live in Settings.
- In **Tools → Phone operator**, enable the Android Accessibility service and **Find the track and play**. Try **Play on device** with a title and player. Pico checks for one matching result and can press Play or reveal hidden YouTube controls. Tap **Stop** to cancel pending actions.
- When local playback is enabled for a supported player, Pico checks for playback before opening a second requested app. Ambiguous matches stop the sequence. Some players hide metadata, and audio activity alone cannot confirm the recording.

### Chat and online features

Chat displays your messages, step results, clickable citations and public HTTPS links. It keeps recent failed requests and their outcomes together for follow-up questions. Online text chat can request Exa web checks. Google Search is available separately in Studio.

### Access and privacy

Accessibility is optional and grants broad device access. Playback matching runs locally. Enabling online control for a selected app can share visible labels with your provider. WhatsApp navigation by position is a separate option and opening a conversation can mark it as read. Camera and screen sharing require separate consent.

Automatic web checks can send the current question or its public links to Exa and excerpts to your chat provider. Disable them in **Settings → Automatic web checks in chat**. Provider limits and charges may apply.

### Verification

On a CMF Phone 2 Pro, the local playback panel started test audio in Spotify, YouTube Music and YouTube. Android reported sustained playback in each app. These tests bypassed speech recognition and model selection. All 14 emulator runs passed.

[Device and emulator results](https://github.com/lukan-lawslaf/PiCo/blob/v0.22/android/tests/results/README.md) · [Operator setup and limits](https://github.com/lukan-lawslaf/PiCo/blob/v0.22/docs/phone-operator.md) · [Model and training details](https://github.com/lukan-lawslaf/PiCo/tree/v0.22/training/final)

SHA-256 for `Pico-English.apk` (301,191,900 bytes)

```text
3827fb0e9ea1ca69530d4db5cfc8b49ccd83d5d9535b1e8b1f9be95345127abf
```
