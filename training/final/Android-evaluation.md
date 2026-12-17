# Pico English on Android · 16 December 2026

Installed and launched the signed development build `0.7-english` on the connected A001 phone. Removed the temporary instrumentation helper after testing. The [export notebook](Pico-English-Export.ipynb) ran on Colab CPU. Maximum absolute next-token logit difference on the FP32 merge probe was 0.0000163. That check precedes quantization.

| Artifact | Verification |
|---|---|
| Cactus v1.14 | 92 INT4 tensors, 55 FP16, 1 INT8 |
| Export ZIP | 239,454,994 bytes, SHA-256 `0b080c8b65b9aad67675ba512862ac47d2b328cad5267b3e52511e297405a0b5` |
| Bundle ID read on phone | `91868e2b7b24d2d37da4137b00d58c9dcd4747e753c7aa65b03b1629631afd3a` |
| Signed APK and installed base APK | 298,472,379 bytes, SHA-256 `0e588be7591212b4b114c5365049e7dc4a48d477ab7d208b5b50cd7a842fac37` |
| Original APK kept for rollback | SHA-256 `a2e721c17d067bcf51a502607d2ed86d078835894784d361e8c221dddd0b1957` |

The signed APK matched the exported archive for all 156 model and license files. The APK requests no Internet permission. The phone's keyboard or speech provider is separate. No network settings were changed.

## Checks on the installed build

- Routes passed 31 checks including proposals for each of the 26 tools, an incomplete timer and a negation. The upgrade suite passed 7 further routing cases, including the noisy AI prompt. These are scripted cases with overlapping intents. No calls, messages, timers or alarms were dispatched.
- The message box displayed “The capital of Italy is Rome.” and the battery action returned a result. Needle recognized the timer before and after LFM. Follow-up and unload/reload checks passed.
- Mirage read “PICO TEST” from a generated image. The Android fallback quoted the text when the description denied it. The LFM observation probe returned seat 17D and declined a price missing from the evidence.
- Sampled process PSS reached 386,140 KiB (377 MiB) in the routing suite. A separate chat test sampled 133,154 KiB after release. These snapshots are not peak RAM measurements.
- A warm timer proposal took 138 ms and the first timer proposal in a fresh routing process took 3,232 ms. Four chat routes in the upgrade suite took 2,224 to 5,527 ms. These times exclude voice recognition.

## Limits

The raw model still rewrote “Get the writing off this image” as “Forget the image.” Android routed the original request to text extraction with review. An unsupported rewrite cannot initiate a memory deletion. The model also gave poor flashlight instructions despite correctly choosing chat. No live microphone, real camera, full 198-case on-device benchmark or unrestricted action execution was tested. Keep confirmations enabled.

See the [Android instructions](../../android/README.md) to reproduce the builds and phone tests.
