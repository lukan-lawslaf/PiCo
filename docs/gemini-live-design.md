# Gemini Live integration for Pico Android

Research checked December 18, 2026. This design describes the proposed integration and the tests needed to establish it works on the device.

## Model and transport

- Default to `gemini-4-live` because the project's authenticated model-list check found it. It is a stable model supporting native audio output, visual input and application functions. Google now recommends `gemini-live-1` for new production installations, but that ID was absent from the project's model list. Keep the model configurable and display an explicit error if it cannot start. [Gemini 4 Live](https://aistudio.google.com/docs/models/gemini-4-live), [Gemini Live 1](https://aistudio.google.com/docs/models/gemini-live-1).
- Use the documented `v1beta` BidiGenerateContent WebSocket at `wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent`. The official raw WebSocket example uses the `key` query parameter. A native client can use the `x-goog-api-key` request header to keep credentials out of URLs. Acceptance of the header should be verified against the real service. [WebSocket guide](https://aistudio.google.com/docs/live-api/get-started-websocket).
- The no-Gradle build uses Java 8 and Android API 26 or newer. `org.java-websocket:Java-WebSocket:1.6.0` (MIT) with `org.slf4j:slf4j-api:2.0.13` provides a small Java transport with its sole runtime dependency. Pin artifacts and checksums, preserve licenses, add their Java classes to the existing javac/D8 pipeline, and exclude Java 9+ variants when required by D8. The library's TLS defaults perform hostname identification. [Pinned POM](https://raw.githubusercontent.com/TooTallNate/Java-WebSocket/v1.6.0/pom.xml), [TLS client source](https://raw.githubusercontent.com/TooTallNate/Java-WebSocket/v1.6.0/src/main/java/org/java_websocket/client/WebSocketClient.java).

Use a separate Gemini-specific credential setting, bound to the Google endpoint and protected with Android Keystore AES-GCM as in `CloudSettings`. Never embed a shared API key in the APK or record it, frame payloads, transcripts or session handles in logs. For publicly provisioned credentials, a trusted backend can mint an ephemeral token using `POST /v1beta/auth_tokens`, and the client connects to `BidiGenerateContentConstrained` using `access_token`. A token ordinarily allows a single session, with one minute to connect and 30 minutes of use. [Ephemeral tokens](https://aistudio.google.com/docs/live-api/ephemeral-tokens).

## Session and message protocol

Send the setup object first and await `setupComplete` before starting microphone or sending user messages. Default thinking mode supports synchronous tool responses and the normal `turnComplete` lifecycle. Higher thinking modes require asynchronous tools and additional interaction-status tracking.

```json
{"setup":{"model":"models/gemini-4-live",
  "generationConfig":{"responseModalities":["AUDIO"]},
  "inputAudioTranscription":{},"outputAudioTranscription":{},
  "systemInstruction":{"parts":[{"text":"You are Pico. Use tools for explicitly requested actions. Wait for actual tool results before reporting their outcome."}]},
  "tools":[{"functionDeclarations":[{"name":"get_battery","description":"Check the battery level."}]}],
  "contextWindowCompression":{"slidingWindow":{}}}}
```

Each client message carries a single top-level protocol field. Use the following shapes (`BASE64` denotes the encoded binary data).

```json
{"realtimeInput":{"audio":{"mimeType":"audio/pcm;rate=16000","data":"BASE64"}}}
{"realtimeInput":{"video":{"mimeType":"image/jpeg","data":"BASE64"}}}
{"realtimeInput":{"text":"What do you see?"}}
{"realtimeInput":{"audioStreamEnd":true}}
{"toolResponse":{"functionResponses":[{"id":"call-id","name":"get_battery","response":{"result":"Battery is 80%."}}]}}
```

The received `serverContent` can include several fields in one message. Decode `modelTurn.parts[].inlineData` as native audio and process every part. Accumulate `inputTranscription.text` and `outputTranscription.text` independently. Flush the playback queue on `interrupted:true`. Handle `turnComplete`, `goAway`, transport closure and server errors. The separate `toolCall.functionCalls[]` carries raw `id`, `name` and `args`. Return the result using the matching ID and name. `toolCallCancellation.ids` cancels pending work for the listed IDs. The persistent Bidi protocol does not require a client-supplied thought signature in the tool result shape. [Wire reference](https://aistudio.google.com/api-reference/live), [Raw message guide](https://aistudio.google.com/docs/live-api/get-started-websocket), [Tools](https://aistudio.google.com/docs/live-api/tools), [Thinking](https://aistudio.google.com/docs/live-api/thinking).

## Android media and actions

- Use `AudioRecord` for mono little-endian PCM16 at 16 kHz. Stream small 20–40 ms buffers from a dedicated worker, using default server voice activity detection. When the microphone is paused, send `audioStreamEnd:true` after its last chunk. Resume with new audio. Use `AudioTrack` streaming playback at 24 kHz mono PCM16. Support acoustic echo cancellation where available and stop queued output on barge-in. Release all media resources when the session ends. [AudioRecord](https://developer.android.com/reference/android/media/AudioRecord), [AudioTrack](https://developer.android.com/reference/android/media/AudioTrack), [Live audio formats](https://aistudio.google.com/docs/live-api/capabilities#audio-formats).
- Make screen sharing an explicit in-session control. Android's `MediaProjection` consent flow can capture a chosen app or display. Use an `ImageReader` surface, correct row padding and rotation, downscale and compress an acquired latest image to JPEG, and release each image. Submit at most one frame per second, and skip stale frames under backpressure. Capture must stop when the user revokes projection. Android 14 and later require fresh consent for each projection and the `mediaProjection` foreground service type; microphone streaming outside the foreground activity requires the microphone service type and runtime permission. Use a notification with a stop action and stop/release on projection callback, lifecycle termination or connection failure. [Media projection](https://developer.android.com/media/grow/media-projection), [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types), [Live video](https://aistudio.google.com/docs/live-api/capabilities#send-video).
- Keep the existing `LiveVoice` local speech loop available as a distinct mode. Gemini Live supplies its own native audio and never needs Android speech recognition or text-to-speech to route its turns.
- Adapt the existing `tools.json` schema to Gemini `functionDeclarations` using only the disclosed name, description and accepted parameters, preserving Pico's schema validation and tool/action permissions. The model selects raw function name and arguments. Validate the returned call locally using `ToolCall.validate`, limit batches to existing Pico bounds, and require online-action confirmation before device actions. The `MainActivity.execute` path currently presents results through `reply`, so pass the actual action completion, cancellation or Android handoff outcome back to Gemini. No synthesized success is sent before execution, and no call is executed twice if a response is retried. Existing `tools.json` contains additional local routing metadata that does not belong in Gemini's declaration.

## Lifetime, usage and verification

Uncompressed Bidi sessions have audio-only and audio-plus-video limits of 15 and 2 minutes respectively. Context compression extends session lifetime. Gemini 4 Live individual sockets have an approximately 60-minute maximum. Handle server shutdown explicitly and optionally resume via server-issued resumable handles without replaying completed device side effects. An idle client closes after 120 seconds even if WebSocket ping/pong works. [Session management](https://aistudio.google.com/docs/live-api/session-management), [WebSocket guide](https://aistudio.google.com/docs/live-api/get-started-websocket).

Gemini 4 Live's published free-tier input/output price is zero. On paid tiers the published rates per million tokens are $0.75 text input, $3 audio input, $1 image/video input, $4.50 text output and $12 audio output. Google's equivalent per-minute estimates are $0.005 for input audio, $0.002 for image/video and $0.018 for output audio. The published free-tier TPM is 65,000. Project-specific quotas and privacy terms apply, including use of free-tier data to improve Google's products. [Pricing](https://aistudio.google.com/docs/models/gemini-4-live#pricing), [Rate limits](https://aistudio.google.com/docs/rate-limits#gemini-4-live).

Verification should distinguish transport, model inference, device validation and actual tool execution.

1. Offline protocol test with synthetic server messages. Assert setup readiness, audio rate and payload decoding, both transcript streams, cancellation IDs, interruption, multiple parts per message, `turnComplete`, matching tool response IDs, invalid tool calls, duplicate IDs, bounded send queues, and safe closure/redaction.
2. Authenticated text smoke test. Wait for setup acknowledgement, ask for a short spoken answer and verify decoded PCM and a transcript. Close the socket cleanly.
3. Audio fixture test. Stream a short explicitly recorded or generated 16 kHz PCM16 mono phrase, end the stream, and verify user transcript, response PCM and turn completion.
4. Screen fixture test. Send a generated JPEG with known colors and a large, unique label, then request its description. Confirm that the response identifies actual pixels. Use no private screen during this test.
5. Tool fixture test. Declare a harmless function, ask for an explicit invocation, record the raw name, args and ID, return a known value, and verify Gemini's subsequent audio/transcript references that value. Separately test an actual device action with user confirmation and check the resulting device state. Report model selection, schema check, confirmation and action outcome separately.
6. Android lifecycle test. Start and stop microphone and sharing, revoke projection, rotate, interrupt playback by speaking, cancel a proposed action, disconnect networking and verify capture and transport resources are released. Repeat with the existing local mode.

The research establishes documented compatibility. An authenticated exchange and on-device checks are required to establish runtime compatibility for this account and Android build.
