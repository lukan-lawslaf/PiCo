# Needle 3 on the CMF Phone 2 Pro with 42 tools

Pico 0.7 English 1K multi · Installed and local APK SHA-256 `2e4c8d4107e3c748c1817c152d9651bb6bb53ce1ec942d4018a7f6346fa189ff`.

## What the model predicted

The [first 80 cases](multi-42.md) include the six Phone demo examples, 24 other sequences, one request per registered tool and eight controls. A [second set](mixed.md) adds 18 varied sequences and two controls. Each prompt went to a fresh Needle context with all 42 schemas. No app/contact rules, trigger metadata, splitting, LFM, memory or dispatch. We scored the same output at both thresholds. The app remains at 75%.

| Requested actions | Cases | All names in order | Also exact typed arguments | Correct / wrong / missed at 75% | Correct / wrong / missed at 70% |
|---|---:|---:|---:|---:|---:|
| One | 42 | 34 | 29 | 16 / 2 / 24 | 17 / 2 / 23 |
| Two | 30 | 21 | 20 | 6 / 2 / 22 | 7 / 4 / 19 |
| Three | 12 | 4 | 4 | 2 / 3 / 7 | 2 / 3 / 7 |
| Four | 6 | 0 | 0 | 0 / 2 / 4 | 0 / 3 / 3 |
| Multi-action total | 48 | 25 | 24 | 8 / 7 / 33 | 9 / 10 / 29 |
| All commands | 90 | 59 | 53 | 24 / 9 / 57 | 26 / 12 / 52 |

One of ten controls passed at both thresholds. “What is a screenshot?” proposed `take_screenshot` at 93.31%. In Pico a user must choose where to save the image. These are development examples, some with repeated subcommands. They do not estimate accuracy on arbitrary speech.

The raw columns compare Needle's returned function array before Pico filtering. Names and argument types must match, strings ignore case, and extra, omitted or reordered actions count as errors. Even equivalent representations (7 AM compared with 07:00), an absent optional SOS reason or a longer photo filter can lose an exact match. A miss means no proposal passed. The validated columns add engine flags, schema, argument presence and the existing negative/conditional veto. One score applies to the whole array. A valid array can still misunderstand the request.

## What changed at 70%

The lower threshold added WhatsApp plus note creation at 72.50%. It also admitted two Bluetooth requests mapped to flashlight and a four-step request missing the Notes launch. The single additional correct standalone proposal was WhatsApp. The app separately has its two existing approved shortcuts for standalone launches and calls.

All six [Cactus Phone sandbox](https://cactuscompute.com/needle3/sandbox.html#device=phone) examples matched the expected Pico calls and arguments. Scores were 27.12%, 52.87%, 40.55%, 73.88%, 50.53% and 76.94% in fixture order. Only the last passed both cutoffs. The engine flagged 600 seconds inferred from 10 minutes as ungrounded. The existing literal and negation checks also conflict with that duration and “do not disturb”.

Nine of the 15 added single-tool examples matched exactly before filtering, seven passed either cutoff. On the [27-tool baseline](multi-27.md), eight compatible multi-action examples gave eight exact predictions. The same eight also matched with 42 tools. The old app rejected multi-call arrays. Baseline cutoff scores are hypothetical per-step checks, not old app results.

## What was executed

- [Actual routing smoke test](rules-42.txt) includes the two approved Java rules and optional LFM rewrite. It did not dispatch actions.
- [Final build test](plan-final.txt) displayed the real three-action brightness, volume and timer preview at 93.92%, canceled it and verified the queue cleared. A separate synthetic time/date plan executed both read-only Android actions and produced a combined reply. Invalid second calls, suppressed calls and confidence boundaries were checked.
- No messages, calls, emergency requests, media changes, album changes, file saves or photo deletions were performed as part of the benchmark. These integrations remain unverified end to end.

[Raw 42-tool outputs](multi-42.jsonl) · [Mixed outputs](mixed.jsonl) · [Baseline outputs](multi-27.jsonl) · [Test instructions](../../README.md#routing-and-tools)
