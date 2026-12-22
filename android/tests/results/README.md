# Pico English 1K verification

## Avatar rendering and upgrade · 0.16

CMF Phone 2 Pro · `0.16-english-avatars` · code 17 · 301,118,752 bytes. The APK installed over 0.15 matched the signed development APK SHA-256 `d07142847d09ebd859491dc25bc206d7af1ebb5a9e2be7c93b396e6ee40e9e3b`. The build passed alignment and v2/v3 signature checks.

The [avatar test](../chat/app/src/main/java/ReadingCheck.java) ran on an emulator. It checked all five previews, verified that previewing leaves Home unchanged, and saved and applied Earth. Motion checks covered blinks, movement outside the eyes, Ghost's stationary crown and Earth's 12-second lunar orbit. Five enlarged poses each were inspected for Black Hole, Mystic and Ghost. [View the picker](../../../docs/avatars-0.16.png).

Run the following with the app and [test helper](../../README.md#pico-english-test-build) installed on a test device.

```powershell
adb shell am instrument -w -e suite avatars dev.pico.assistant.check/.Probe
```

These checks cover the avatar UI and the installed package. The routing, memory and provider results below belong to their listed builds.

## Backgrounds and model controls · 0.12

CMF Phone 2 Pro · `0.12-english-scenes` · code 13 · 300,595,028 bytes. The installed APK matched development APK SHA-256 `b179c8e2a30a00816c7cb2bea03ddacc7104beec52bf75a06691466f9f31b7e3`.

- The [background picker](../../../docs/backgrounds-0.12.png) contains five WebPs totaling 785,616 bytes plus Valley. The signed APK grew by 791,188 bytes (0.26%) over the 299,803,840-byte procedural 0.12 build. The full-resolution originals and test previews are outside the APK.
- The phone rendered [Pixel on Home](../../../docs/pixel-0.12.png) and [Dither during the intro](../../../docs/dither-0.12.png). The custom background check used a synthetic content URI and an isolated directory to verify preview, WebP storage, reload and removal. No personal photo was required.
- A read-only Android 16 emulator running the same UI without the bundled models verified the timed transition from Valley to Pixel, three different intro images, and six-line replies over all five new scenes. The hardware graphics run confirmed that the first launch completed the welcome, the next launch opened Home directly and all 85 lines of a long reply were reachable. Interruptions on the CMF prevented an uninterrupted timer measurement on that device.
- The controls, copilot and pico10 suites passed on the CMF. They exercised the model settings, all five OpenRouter efforts, custom API isolation, Gemini request formats, document exports, saved chat operations, phone action review boundaries and attachment handling.
- A metadata-only Google catalog check with the saved key returned 7 Live, 16 Search and 8 image candidates after filtering by methods and model family. Availability can change. No paid generation or Live stream was used to establish project access.

## Home and welcome · 0.11

CMF Phone 2 Pro · `0.11-english-orbit` · code 12 · 299,773,448 bytes. The installed APK and the signed development build matched SHA-256 `f13a688430c9d43f1c244d9952f97d16dd78f0b6cdbd7f1566b6c9d595b1c7bf`.

- The reading suite exercised the welcome, Back dismissal, a first launcher open with automatic completion and a second launch straight to home. It restored the initial welcome preference.
- The synthetic draft used the full-width editor. The reply cleared the moving avatar. All 85 lines of the overflow fixture were reachable, and the next short answer reset the scroll position.
- Controls verified attachment removal, the review toggle, mismatched arguments and foreground time and date readings. These tests did not call cloud providers.
- [Intro](../../../docs/intro-0.11.png) · [Home](../../../docs/home-0.11.png) · [Draft](../../../docs/editor-0.11.png) · [Reply](../../../docs/reply-0.11.png). These are renders of Pico's own view tree on the phone, without the system keyboard or status icons.

## Phone actions, Auto and Gemini integration · 0.10

CMF Phone 2 Pro · `0.10-english-live` · code 11 · 299,779,736 bytes. Installed and local SHA-256 matched at `905e9ab110958b1d61252066cd4e10ebdb5427c3f0a240c83ef269e89b146157`. Neither saved key appeared in the 176 decompressed APK entries. Removed the separate test APK and verified a cold launch of Pico.

| Check | Result and scope |
| --- | --- |
| `dependent` | Twice, the free Nemotron model requested the date and time and used the actual Android readings to create a note. The instrumentation harness verified the saved content and rolled back the test transaction. This exercised the model and executor, without voice input. |
| `nemotron_steps` | The same provider selected battery, volume and storage. With synthetic results it calculated the expected 55-point difference. |
| `online_ui` | **Blocked**. The composer routed the generated worksheet to `nvidia/nemotron-3.5-super-vl:free`. The provider returned HTTP 503 twice with diagnostics enabled. No answer or phone action. The historical 0.9 pass below does not validate this build. |
| `pico10`, `controls` | Seven device readings, validation boundaries, permission and review gates, local chat search and management, Office round trips and attachment removal passed. Device actions enabled. Auto showed Online. No physical network interruption tested. |
| `copilot`, `reading`, `context` | Online history limits, provider credential isolation, simulated speech transitions, six-page PDF, scrolling through 85 lines and local context selection passed. |
| Gemini Live and Studio | Confirmed the Google model listing and encrypted credential provisioning. Only fixtures exercised Live setup, media events, interruptions, tool cancellation and Studio responses. No real Google Live, search or image session. Automatic approval review blocked a live API test because billing could not be ruled out. |

### Offline measurements on this phone

| Isolated benchmark | 0.9 | 0.10 final |
| --- | ---: | ---: |
| Needle cold pair | 8.02 s | 7.72 s |
| Needle warm pair median | 354 ms | 258 ms |
| LFM cold | 2.27 s | 1.42 s |
| LFM warm median | 1,175 ms | 858 ms |
| Both loaded, process PSS | 481,146 KiB | 480,804 KiB |
| After release, process PSS | 234,134 KiB | 234,208 KiB |

Warm Needle measures both registry orders across 12 pairs. These are local synthetic runs, not end-to-end voice latency. Timing varies across runs. The final loaded process used about 470 MiB, above the original 450 MB RAM target. See the [0.10 guide](../../../docs/pico-010.md) for action limits and review settings.

## Direct online vision and multilingual chat · 0.9

CMF Phone 2 Pro · `0.9-english-vision` · code 10. Local and installed APK SHA-256 matched at `4f9a9e04ffd6632edb7c26fc1241381aa497ed328a2e7dbad694145ea2ad937c`. The online checks used the saved OpenRouter credential and generated fixtures with `nvidia/nemotron-3.5-super-vl:free`.

| Check | Observed on the installed build |
| --- | --- |
| `online_ui` | Cancel preserved the attachment draft. Sending through the composer displayed the expected worksheet code, area and vision badge. The provider reported 239 reasoning tokens. |
| `online` image | Read IMG-5MC5P and calculated 13 × 7 = 91 cm². The provider reported 288 reasoning tokens. |
| Text follow-up | Recalled the code and area in Hindi with one preceding exchange and no image resend. The provider reported 596 reasoning tokens. |
| PDF input | Read PDF-VKEFP from the rendered first page. The provider reported 67 reasoning tokens. |
| `copilot` | Passed history eviction by count and character limit, tool isolation, endpoint validation, Keystore binding, simulated voice turns, PDF picker intent and six-page export rendering. |

These fixtures verify routing and a small set of answers. They do not measure general accuracy on handwritten questions or complex diagrams. Hindi microphone recognition and spoken output were not tested. The test helper was removed after verification.

## Optional online mode and live voice · 0.8

CMF Phone 2 Pro · `0.8-english-copilot` · signed and installed APK SHA-256 `60aaab025d619ce44db381b3b58d8ba91af08d6afe202357006ca0da42ebb904`. The ignored developer environment file and key were absent from all APK entries.

| Test | Observed result |
| --- | --- |
| Synthetic desktop requests | Nemotron returned chat text and a single ten-second timer call. Decider accepted a matching ten-second proposal and rejected a sixty-second mismatch. |
| Android USB smoke | Real Nemotron chat, exact ten-second timer arguments and Decider approval passed. No timer was started. The key survived an app update, decrypted successfully and could not be reused on a different base. Online mode stayed off. |
| Cloud document | The initial synthetic request passed Decider but the phone was locked. On the unlocked phone, a fresh request in the online UI opened Review PDF. Choosing Downloads saved `Pico Gravity Test.pdf` (21,254 bytes). The retrieved file matched the phone's SHA-256 and rendered with the full title and paragraph visible. |
| Local PDF | Picker intent verified. All six pages of synthetic text rendered with nonblank content in Android PdfRenderer. No personal document was written. |
| Live voice | Simulated callbacks verified turn order, duplicate suppression, silence limit, timeout, stopping, stale callbacks and long TTS chunks. The phone reported one installed English speech pack and 21 offline English voices. The subsequent live test used the phone microphone and speaker with online chat and device actions off. Both spoken answers were audible. |
| Offline mode | Disabling device actions survived activity restart, routed simulated dictation to LFM chat, and re-enabling restored shortcuts. |

During the live test the first transcript included an extra leading “France” and the answer correctly identified Paris. After playback the microphone reopened automatically. The second transcript was “What is 2 + 3” and the spoken answer was “2 plus 3 is 5.” The listener confirmed both replies were clear. Saying “Stop live” produced another chat turn. Use the on-screen Stop live control to end a session. Pico returned to Tap to talk with no active recording.

These are smoke checks. They do not establish accuracy across the full registry, other providers or different speech conditions.

## Earlier 42-tool build with chat-only mode

CMF Phone 2 Pro · `0.7-english-1k-modes` · installed and local APK SHA-256 `b505f90ea1f43d87fe7d3ff910b77bee9ed16f179385e569b85293b535509f41`.

[Registry comparison](registry-check.md) · [Agreement policies](agreement.md) · [Settings test](optimized-modes.txt) · [Limits and timings](optimized-plan.txt) · [Full router traces](optimized-rules.txt)

The 19-tool candidate kept the 15 exact high-confidence singles without the screenshot false positive, the two owner-approved focused tools, and speak and note search from successful pairs. Both registries saw 100 development and 40 additional English requests. With the output capped at two actions and two matching predictions, 42 tools produced 43 correct proposals and zero incorrect proposals on the 100 eligible commands. 57 commands were missed. The shorter list produced 40 correct and seven incorrect proposals across all command cases. Neither result includes the standard Java shortcuts or LFM fallback. On the 40 fresh examples alone the full list had fewer correct proposals (15 vs 17), and fewer wrong ones (zero vs three). The full list had three false proposals on 18 controls overall, compared with two for the short list. Pico retains 42 schemas and shows selected examples.

The raw tests use one Needle model with fresh context and opposite schema orders. All 22 requests for three or more actions had no accepted plan under the selected policy. Only the predicted count is enforceable. The first and second order can both miss an action. The first 100 cases informed the policy. Treat these as engineering tests, not an independent estimate of future accuracy. The file names prefixed with reverse refer to the second order. Raw scores were collected on the phone before optimizing prefix reuse. The final build was checked separately with the linked production router and UI tests.

The first three-action request was blocked at 93.92%. The first pair took 5,131 ms while preparing the second prefix. The same pair took 606 ms warm. Other warm tests ranged from 319 to 369 ms. A full schema reload after a focused command took about four seconds. Two prefixes raised process PSS from 123,517 to 201,907 KiB in the plan test. During the combined routing suite, Android reported 494,016 KiB PSS (about 482 MiB) in one sample. These measurements include test instrumentation and are not peak RAM bounds. The second linked runtime added about 1.08 MB to the APK.

Known misses include “Cancel my timer” (disagreement, then clarification). “Stop the timer” validated. The full-list test misread “What is a screenshot?”, “How do I take a picture?” and “What is Bluetooth used for?” as tool requests. The last proposed an app launch and would face the existing standalone rule check. Review of actions without arguments is enabled by default. Chat-only mode bypasses all device routing.

## Earlier 42-tool build

[Multi-action experiments, 75% and 70% comparisons and execution checks](multi-summary.md)

## Previous 27-tool build

CMF Phone 2 Pro · `0.7-english-1k-tools` · installed APK SHA-256 `25f776398cf696b6948f25477dc7025ef5f87c1c0f781d265515c03edc735579`.

The [website Phone preset](https://cactuscompute.com/needle3/sandbox.html#device=phone) exposes a simulated phone. The public HTML inspected during this run defines 23 tools, including 16 possible app names. Its call and launch schemas include regular-expression triggers. The demo requests confirmation below 35% for ordinary proposals, makes exceptions for trigger matches, and simulates a photo by flashing its camera view. Its model revision matches the one pinned in Pico's setup_needle.py. See also the [Cactus guide to tool design](https://www.cactuscompute.com/blog/designing-tools-for-needle).

Pico uses the same idea for **two approved actions**. A pattern selects the app-launch or dial schema and Needle supplies its argument. An unmatched request sees all 27 tools. A retry cannot authorize an app launch or dial without the original matching rule. Both attempts require at least 75%. Android opens a dialer for review or a still camera with a manual shutter. No web sandbox code is executed by Pico.

* [Schema comparison](schema-comparison.md) includes the 26-tool baseline, description and naming changes, a camera addition, native triggers and Java selection. G and H produced identical calls and confidence on these prompts. J and the installed build use explicit Java selection. Scores on those requests measure argument extraction given the chosen tool.
* **Order sensitivity**. In the first 27-tool build, cancel and status failed. Moving the timer group to the end restored those calls. The date request dropped to 59.88%, and the OCR request incorrectly passed as an image description at 80.23%. Different variants were selected using this test set, so these comparisons are development measurements. Independent phrasing will be needed to estimate general performance.
* [Threshold and retry report](tools-sweep.md) and [raw capture](tools-sweep.jsonl) use 37 commands and 22 controls. The sweep uses the real models and validators in a test harness. It samples fallback up to the 80% comparison point. At the installed 75% threshold, only one retry added an exact proposal, for “Dial kunal”.
* [Production router traces](rules-final.txt) exercise the installed router directly on twelve synthetic inputs, including the three reported failures. [Separate camera and safety probes](camera.md) include the false positive on “How do I take a photo?”. The 59-prompt test excludes those additional camera probes. No test tapped the shutter, launched a target app, looked up contacts or placed a call.

To repeat the schema experiment after installing the app and its test helper, run from the Android directory with PowerShell 7.

```powershell
$logs = foreach ($v in 'B','C','D','E','F','G','H','I','J','live') {
    $log = "build/schema-$v.txt"
    adb shell am instrument -w -e suite trial -e variant $v dev.pico.assistant.check/.Probe > $log
    $log
}
python -X utf8 tests/schema_score.py @logs > build/schema-comparison.md
adb shell am instrument -w -e suite trial -e variant camera dev.pico.assistant.check/.Probe > build/schema-camera.txt
python -X utf8 tests/camera_report.py build/schema-camera.txt > build/camera.md
adb shell am instrument -w -e suite rules dev.pico.assistant.check/.Probe > build/rules-final.txt
adb shell am instrument -w -e suite sweep dev.pico.assistant.check/.Probe > build/tools-sweep.txt
python -X utf8 tests/threshold_sweep.py build/tools-sweep.txt build/tools-sweep.jsonl > build/tools-sweep.md
```

## Archived 26-tool build

### Threshold comparison

The [59-prompt sweep](thresholds.md) compares the same device predictions at 80%, 70%, 65% and 50%. [Raw outputs](thresholds.jsonl) include the original model flags, independent argument checks and fallback attempts. The phone stayed at 80%. The capture resumed at case 35 after the test reader encountered an empty call without validation metadata. Missing flags cannot authorize a proposal. Each prompt starts an independent conversation.

For the archived comparison, use the previous build and its corresponding test helper.

```powershell
adb shell am instrument -w -e suite sweep dev.pico.assistant.check/.Probe > build/thresholds-full.txt
python -X utf8 tests/threshold_sweep.py build/thresholds-full.txt build/thresholds.jsonl > build/thresholds.md
```

CMF Phone 2 Pro, Android package `dev.pico.assistant`, build `0.7-english-1k`. The installed and local APKs shared SHA-256 `60ae5a9a258a0c6fbd61bdeb9102c541291eff2d53ce627096c2c82c2237d587`.

## What the phone measured

1. [Needle alone](needle.md) ran through the native engine with the complete registry, one English example per tool. [Before the change](needle.jsonl) and [after installation](needle-1k.jsonl), all 26 predictions agreed on calls, arguments, scores and validation flags. Timing and throughput varied. The expected answers were joined after inference.
2. [The full router](phone-1k.md) had the same 26 prompts. Of 10 proposals, 9 were exact. The one incorrect proposal was `describe_image` for “Describe my screen”. The other 16 requests went to LFM. Fifteen received WORK with no accepted retry. “Forget name” received CHAT. No benchmark dispatched an Android action.
3. [Mixed conversation](mixed-1k.txt) tested the final label decoder. “Hello, how are you?” went to CHAT. “Set a timer” went to ASK. The negated request received an unhelpful chat response but proposed no action. Both the noisy AI question and the request for a simpler explanation went to WORK, followed by rejected retries. The same run generated a reply with 928 formatted input tokens and rejected 929, reserving 96 output tokens. Sampled process PSS reached 394,890 KiB. This is not a continuous peak measurement.
4. The separate context test inserted unique synthetic facts and a note in a transaction. It verified two matching saved facts, exclusion of the note, the most recent three turns and rollback. It did not start a real timer.

## How to interpret the scores

The 17 exact calls include six tools requiring no arguments. On the 18 requests that required arguments, 11 calls matched every typed value. Two other predictions used equivalent representations (`19:30` for `7:30 PM` and `wifi` for `Wi-Fi`). The strict score excludes both. This small test measures these specific prompts and does not establish general accuracy or the false-positive rate on conversations.

The LFM classifier uses the first distinct token of each permitted label and an equal bias for all three candidates. It does not use a keyword map. An invalid decoder result cannot authorize a call. The exact input phrases, frozen targets, test code and [reproduction instructions](../../README.md#pico-english-test-build) are available locally.
