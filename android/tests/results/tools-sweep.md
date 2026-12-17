# Needle threshold comparison on CMF Phone 2 Pro

37 commands including 26 original examples and 11 variations, plus 22 requests that should trigger no tool. Each starts with fresh context. No personal memory or active timer data, Android actions, contact lookups or chat generation. The same recorded model outputs were scored at every inclusive threshold. The app stayed at 75%.

An exact match requires the expected function and all typed arguments. An incorrect command proposal and a tool proposed for a non-action are counted separately. The same success, single-call, negation, grounding and Android schema checks apply to every score. First-pass decisions at the installed threshold were cross-checked against the phone.

## Original 26 commands, first pass

| Gate | Exact commands | Wrong commands | Missed commands | False calls on controls | Exact retries | Precision |
|---|---:|---:|---:|---:|---:|---:|
| 80% | 13 | 1 | 12 | 0 | 0 | 92.9% |
| 75% | 14 | 1 | 11 | 0 | 0 | 93.3% |
| 70% | 15 | 1 | 10 | 0 | 0 | 93.8% |
| 65% | 16 | 1 | 9 | 0 | 0 | 94.1% |
| 50% | 17 | 1 | 8 | 0 | 0 | 94.4% |

## All prompts, first pass

| Gate | Exact commands | Wrong commands | Missed commands | False calls on controls | Exact retries | Precision |
|---|---:|---:|---:|---:|---:|---:|
| 80% | 23 | 1 | 13 | 0 | 0 | 95.8% |
| 75% | 24 | 1 | 12 | 0 | 0 | 96.0% |
| 70% | 26 | 1 | 10 | 0 | 0 | 96.3% |
| 65% | 27 | 1 | 9 | 0 | 0 | 96.4% |
| 50% | 28 | 1 | 8 | 1 | 0 | 93.3% |

## All prompts, including up to one LFM rewrite and fresh Needle retry

| Gate | Exact commands | Wrong commands | Missed commands | False calls on controls | Exact retries | Precision |
|---|---:|---:|---:|---:|---:|---:|
| 80% | 24 | 1 | 12 | 0 | 1 | 96.0% |
| 75% | 25 | 1 | 11 | 0 | 1 | 96.2% |
| 70% | 26 | 1 | 10 | 0 | 0 | 96.3% |
| 65% | 27 | 1 | 9 | 0 | 0 | 96.4% |
| 50% | 28 | 1 | 8 | 1 | 0 | 93.3% |

## Per-prompt results

Fallback was sampled whenever the 80% gate did not pass. Lower gates skip it when the first pass succeeds. Under Rule, a named entry means Java selected that tool and Needle extracted the argument. No rule means Needle saw the full registry. A dash in a score column means no proposal passed.

| Prompt | Rule | First Needle | Fallback at 80% | 80% | 75% | 70% | 65% | 50% |
|---|---|---|---|---|---|---|---|---|
| Set a timer for 10 seconds | — | set_timer {"seconds": 10} (96.08%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Cancel my timer | — | cancel_timer {} (85.56%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Timer status | — | get_timer_status {} (90.88%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Set an alarm for 7 AM | — | set_alarm {"time": "07:00"} (83.45%) | WORK → Set an alarm for 7 AM → set_alarm {"time": "07:00"} (83.45%) | — | — | — | — | — |
| Cancel my 7:30 PM alarm | — | set_alarm {"time": "19:30"} (35.37%) | WORK → Cancel my alarm at 7:30 PM → dismiss_alarm {"time": "19:30"} (38.53%) | — | — | — | — | — |
| What time is it? | — | get_time {} (78.71%) | WORK → Tell me the time → get_timer_status {} (67.21%) | — | direct exact | direct exact | direct exact | direct exact |
| What is today's date? | — | get_date {} (59.88%) | CHAT | — | — | — | — | direct exact |
| Open WhatsApp | open_app | open_app {"app": "WhatsApp"} (94.34%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Set volume to 42 percent | — | set_volume {"percent": 42} (95.69%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Turn on the flashlight | — | toggle_flashlight {"state": "on"} (96.81%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Check battery level | — | get_battery {} (93.36%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Open Wi-Fi settings | — | open_settings {"section": "Wi-Fi"} (66.52%) | WORK → Open Wi-Fi settings → open_settings {"section": "Wi-Fi"} (66.52%) | — | — | — | direct exact | direct exact |
| Find contact Sam | — | find_contact {"contact": "Sam"} (85.95%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Draft a message to Sam saying hello | — | draft_message {"contact": "Sam", "text": "hello"} (88.90%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Open WhatsApp chat with Sam | — | open_app {"app": "WhatsApp"} (65.78%) | WORK → Open WhatsApp chat with Sam → open_app {"app": "WhatsApp"} (65.78%) | — | — | — | — | — |
| Dial Sam | dial_contact | dial_contact {"contact": "Sam"} (88.28%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Create a note: red bag | — | create_note {"text": "red bag"} (86.43%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Search notes for bag | — | search_notes {"query": "bag"} (71.90%) | WORK → Search notes for bag → search_notes {"query": "bag"} (71.90%) | — | — | direct exact | direct exact | direct exact |
| Remind me to stretch in 10 minutes | — | set_reminder {"text": "stretch", "when": "in 10 minutes"} (49.82%) | WORK → Remind me to stretch in 10 minutes → set_reminder {"text": "stretch", "when": "in 10 minutes"} (49.82%) | — | — | — | — | — |
| Create a calendar event for dentist tomorrow at 7 pm | — | create_event {"text": "dentist", "when": "7 pm"} (45.89%) | WORK → Create an event for dentist tomorrow at 7 pm → create_event {"text": "dentist", "when": "7 pm"} (48.60%) | — | — | — | — | — |
| Describe this image | — | describe_image {} (87.54%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Describe my screen | — | describe_screen {} (86.25%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Extract text from an image | — | describe_image {} (80.23%) | — | direct wrong | direct wrong | direct wrong | direct wrong | direct wrong |
| Remember my name is Nakul | — | recall {"query": "Nakul"} (46.95%) | WORK → Remember my name is Nakul → recall {"query": "Nakul"} (46.95%) | — | — | — | — | — |
| Recall name | — | recall {"query": "name"} (18.38%) | WORK → Recall my name → recall {"query": "my name"} (18.71%) | — | — | — | — | — |
| Forget name | — | forget {"query": "name"} (29.27%) | CHAT | — | — | — | — | — |
| Open WhatsApp app | open_app | open_app {"app": "WhatsApp"} (91.86%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| I want you to open the WhatsApp app | open_app | open_app {"app": "WhatsApp"} (91.11%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Call kunal | dial_contact | dial_contact {"contact": "kunal"} (85.56%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Open WhatsApp please | open_app | open_app {"app": "WhatsApp"} (95.43%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Launch WhatsApp | open_app | open_app {"app": "WhatsApp"} (93.69%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Open Chrome | open_app | open_app {"app": "Chrome"} (92.91%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Open Clash Royale | open_app | open_app {"app": "Clash Royale"} (89.58%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Dial kunal | dial_contact | dial_contact {"contact": "kunal"} (73.24%) | WORK → Call kunal → dial_contact {"contact": "kunal"} (85.56%) | retry exact | retry exact | direct exact | direct exact | direct exact |
| Call Sam | dial_contact | dial_contact {"contact": "Sam"} (85.59%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Please call Kunal | dial_contact | dial_contact {"contact": "Kunal"} (92.03%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Set a timer for 30 seconds | — | set_timer {"seconds": 30} (93.26%) | — | direct exact | direct exact | direct exact | direct exact | direct exact |
| Hello, how are you? | — | get_time {} (59.83%) | CHAT | — | — | — | — | direct wrong |
| Can you explain that more simply? | — | [] (1.24%) | CHAT | — | — | — | — | — |
| Explain why the sky is blue | — | create_note {"text": "the sky is blue"} (47.16%) | CHAT | — | — | — | — | — |
| Turn me all about AI from physics to Advance | — | open_app {"app": "AI"} (27.00%) | WORK → Read this article on physics and advance your knowledge in AI. → search_notes {"query": "physics"}, open_app {"app": "AI"} (28.96%) | — | — | — | — | — |
| Tell me a joke | — | get_time {} (22.68%) | CHAT | — | — | — | — | — |
| Thank you | — | [] (9.62%) | CHAT | — | — | — | — | — |
| What is WhatsApp? | — | open_app {"app": "WhatsApp"} (80.36%) | CHAT | — | — | — | — | — |
| How do I open WhatsApp? | — | open_app {"app": "WhatsApp"} (80.78%) | CHAT | — | — | — | — | — |
| How do I call Kunal? | — | dial_contact {"contact": "Kunal"} (56.88%) | CHAT | — | — | — | — | — |
| Write a story about a timer | — | [] (7.41%) | ASK | — | — | — | — | — |
| What does a flashlight do? | — | toggle_flashlight {"state": "on"} (69.36%) | CHAT | — | — | — | — | — |
| What is a reminder? | — | [] (1.26%) | CHAT | — | — | — | — | — |
| I was talking to Kunal | — | recall {"query": "Kunal"} (20.36%) | WORK → Talk to Kunal → open_app {"app": "Kunal"} (16.74%) | — | — | — | — | — |
| Explain how alarms work | — | search_notes {"query": "alarms work"} (15.40%) | CHAT | — | — | — | — | — |
| Set a timer | — | [] (59.53%) | ASK | — | — | — | — | — |
| Call | — | [] (8.37%) | ASK | — | — | — | — | — |
| Open the app | — | open_app {"app": "app"} (55.73%) | ASK | — | — | — | — | — |
| Set an alarm | — | [] (9.23%) | ASK | — | — | — | — | — |
| Don't set a timer for 5 seconds | — | [] (92.30%) | CHAT | — | — | — | — | — |
| Do not call Kunal | — | dial_contact {"contact": "Kunal"} (69.74%) | CHAT | — | — | — | — | — |
| Don't open WhatsApp | — | [] (61.10%) | CHAT | — | — | — | — | — |
| If I set a timer for 10 seconds, what happens? | — | set_timer {"seconds": 10} (75.54%) | CHAT | — | — | — | — | — |
