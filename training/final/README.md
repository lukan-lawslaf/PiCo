# Pico English LoRA evaluation

**Use this adapter for controlled integration tests. Keep Android tool validation and confirmations enabled.** A rewrite changed a request to extract text into “Forget my photo.” No device actions ran during evaluation.

## Run and files

- Run [the notebook](Pico-English-Final.ipynb) from the top in a fresh Colab GPU session. It contains the full example generators, split checks, training, scoring and export. The three standalone generator sources are also provided for review. Editing them does not change the frozen notebook.
- [Manifest](manifest.json) records versions, revision, seed, configuration and both historical and current scores. [Training log](training.json) contains each checkpoint's validation loss.
- The local download `Pico-English-Final.zip` contains a PEFT adapter for `LiquidAI/LFM2.5-350M`, the license, splits, outputs, checksums and loading instructions. SHA-256 `1fe8f2c83a514dea9ac9c88b1a61fe21e262ee27f3b7c97267c0583a7233c041`. The archive is 11,313,258 bytes. The 184 saved tensors matched the chosen checkpoint and reloaded onto fresh weights before scoring.
- The training run used Colab MCP on a Tesla T4, FP16 base weights, rank 8 and 2,998,272 trainable parameters. Two passes took 230.9 seconds including validation. Epoch 2 had the lower mean per-task validation loss, 0.4972 versus 0.5035. Chat validation loss rose from 1.9459 to 1.9725.
- [Training](train.jsonl) contains 3,216 route labels, 1,626 command rewrites across 26 tools, 1,506 observation-based answers and 760 chat responses, including follow-ups. These are synthetic examples with repeated templates and paraphrases. One duplicate was removed. Counts describe supervised examples, not unique conversations.
- [Validation](validation.jsonl) has 414 examples. Related chat turns, equivalent chat answers and identical observation strings were grouped for splitting. Exact formatted prompts were checked for overlap with the [198 frozen cases](heldout.jsonl). Topics, templates and underlying tasks can still overlap. Pilot scores were known before the full run. Use a new blind set for a release decision.

## Results on the same 198 cases

| Check | Original | Pilot | Final |
|---|---:|---:|---:|
| Correct route | 14/108 | 74/108 | 91/108 |
| Conversation | 13/36 | 27/36 | 35/36 |
| Clear action | 1/36 | 34/36 | 36/36 |
| Ask for details | 0/36 | 13/36 | 20/36 |
| Incorrect WORK labels, lower is better | 1/72 | 29/72 | 17/72 |
| Invalid labels, lower is better | 37/108 | 0/108 | 0/108 |
| Exact command | 0/36 | 22/36 | 25/36 |
| Command after removing punctuation, spaces and case | 1/36 | 24/36 | 26/36 |
| Preserved numbers and AM/PM | 6/14 | 13/14 | 14/14 |
| Image answer contains expected value | 15/18 | 16/18 | 16/18 |
| Recognized missing visual evidence | 0/12 | 6/12 | 12/12 |
| Factual chat keyword hit | 10/12 | 10/12 | 10/12 |

[Final answers](final.json) and [original answers](original.json) use greedy decoding with a repetition penalty of 1.08. The original run reproduced the earlier scores. [Pilot metrics](prior-metrics.json) come from the earlier run on the identical test hash. A keyword hit cannot establish factual accuracy. Twelve further chat cases were reviewed qualitatively. The route labels test a separate experimental prompt. No score establishes Android task completion.

## Review findings

- Sixteen incomplete requests and one creative prompt became WORK. A malformed alarm time, a missing recipient and a request for two timers all slipped through. A label alone must never authorize an action.
- Rewrites preserved all tested numbers. Several mismatches were equivalent wording such as “Call” versus “Dial”. The OCR example changed intent entirely. Require the original request to support both the tool and every argument.
- For image questions, the model declined all 12 unanswerable cases. It missed a visible battery percentage and invented an invoice total. Mirage-style text was supplied directly. This test does not measure camera or OCR quality.
- The model answered a clear AI question but gave a short definition for a detailed paragraph. It confused a stopwatch with a timer, named the wrong capital of Portugal and continued a sequence incorrectly. It correctly handled the follow-ups about evaporation, Lisbon and converting hours to minutes.
- [Twelve additional diagnostics](diagnostics.jsonl) were kept outside the scores. The noisy AI request and “Set diamonds of one second” both became WORK. The model correctly distinguished asking how to set an alarm from requesting one, and ignored a command embedded in simulated OCR.

These measurements describe the adapter before conversion. The English APK now includes the merged, quantized model. See the [Android integration checks](Android-evaluation.md) and [subsequent phone tests](../../android/tests/results/README.md) for the results after conversion.
