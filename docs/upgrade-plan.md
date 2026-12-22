# Pico 0.10 implementation and acceptance plan

The baseline is the tested 0.9 source build. Keep the existing app ID, signing key and local data. Use the Microsoft consumer Android app as a capability reference, with Pico's own interface and accounts. See the [comparison](copilot-android-audit.md), [Android action audit](android-actions-audit.md) and [Gemini API notes](gemini-live-design.md). Findings in those research notes describe the baseline. Check the test report for delivered behavior.

## Build order

1. **Verify the environment.** Check the target phone and SDK, available Google Live models, pinned WebSocket dependencies, and the offline build. Establish a repeatable phone test for local latency and memory.
2. **Make the route explicit.** An opted-in Auto setting follows Android's validated network and saved provider. Local mode keeps local text on device. Never silently replay a failed cloud action. Keep credentials separate in Android Keystore and out of artifacts.
3. **Build the action loop.** Give Nemotron structured Android tools, inspect the actual output of each permitted step, and return bounded observations for dependent calls. Apply schema and permission checks, user-selected autonomy, a finite action count, cancellation, repeated-call protection and separate handoff states. Keep Needle's local limit separate.
4. **Bring Live into the foreground.** The user starts microphone, screen or camera sharing explicitly. Android's capture chooser controls the scope. Provide a visible notification, mute, video pause and stop. Isolate sessions, drop canceled tool results, and stop capture on lock, disconnect or termination. Verify against generated fixtures without activating a personal microphone or sharing personal screens in tests.
5. **Make everyday use easier.** Give chats a library, search, pinning, projects, privacy controls, edit/reuse, copy, sharing and export. Add mobile-friendly chat and voice controls, readable sources, files and creation workflows. Separate features backed by optional online services from local functions.
6. **Measure and ship locally.** Exercise permission denial, lost connectivity, history boundaries, review gates, live protocol, image and PDF paths, local inference, signed APK contents and version on the CMF. Record successes and gaps. No public upload in this iteration.

## Scope and boundaries

Model calls do not grant Android privileges. An app launch, a draft or a settings panel is a handoff, never evidence that a user sent a message or changed a setting. Do not add arbitrary shell execution, hidden accessibility control, background listening on boot or implicit screen sharing. Keep screen content, tool outputs and imported files separate from the human's instructions. Office tenant access, provider accounts, quotas, paid generation and third-party user confirmations remain external dependencies.

## Runtime choice

Keep the validated Cactus C++ inference runtime with its memory-mapped INT4 weights and use Java for Android services, windows, permissions and storage. Moving these bindings to Rust would add a new Android native toolchain and JNI boundaries without changing model size, GPU time, service latency or platform permissions. Consider Rust for a separately measured hot path or shared portable library. Record memory and latency on hardware before choosing a rewrite.
