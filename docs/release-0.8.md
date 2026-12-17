## Pico 0.8 for Android

Download **Pico-English.apk** for ARM64 Android phones. This development-signed build is 299,575,517 bytes and starts offline. It includes the local models. No provider key is bundled.

### Try it

1. Ask “Set a timer for 10 seconds” or switch off **Settings → Device actions** for chat only.
2. Enable voice replies and tap **Live voice**. Grant microphone access, then tap again to start. Pico waits for playback to finish before listening again. Keep the app in the foreground.
3. In **Settings → Online mode**, add your API key and select an OpenAI-compatible chat model. The default is Nemotron 3.5 Super VL on OpenRouter. The optional Perplexity Decider check reviews proposed tools. Android asks for approval before running any online action.
4. Ask for a short PDF lesson or use **Activity → Save latest reply as PDF** to export an answer locally.

### Privacy and limits

This version adds network permission. Online mode sends your text or speech transcript and recent online chat turns to your provider. With Decider enabled, it also sends the request and proposed arguments for review. Provider logging, rate limits and charges may apply. Keep personal and confidential information out of free models. Photo attachments stay local.

Android 8 or later is required. Local LFM needs ARM64 FP16 and dot product instructions. Live voice requires Android 12 or later with an on-device English recognizer and an offline English voice. It supports alternating turns in the foreground. There is no wake word. Up to two proposed actions can be reviewed at once.

On a CMF Phone 2 Pro, chat and timer proposals passed the OpenRouter smoke checks. Local PDF rendering passed on six pages. Voice tests used simulated speech callbacks. The PDF draft was generated but the review could not be verified while the screen was locked. [Phone test details](https://github.com/lukan-lawslaf/PiCo/blob/v0.8/android/tests/results/README.md)

### Model changes and verification

Pico English modifies LiquidAI LFM2.5-350M with an English LoRA merged and converted to Cactus INT4. The APK includes the LFM Open License and Cactus licenses in its assets. [Training and evaluations](https://github.com/lukan-lawslaf/PiCo/tree/v0.8/training/final)

SHA-256 for `Pico-English.apk`

```text
60aaab025d619ce44db381b3b58d8ba91af08d6afe202357006ca0da42ebb904
```
