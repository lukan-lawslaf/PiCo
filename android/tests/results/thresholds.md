# Needle threshold comparison on CMF Phone 2 Pro

37 commands including 26 original examples and 11 variations, plus 22 requests that should trigger no tool. Each starts with fresh context. No personal memory or active timer data, Android actions, contact lookups or chat generation. The same recorded model outputs were scored at every inclusive threshold. The app stayed at 80%.

An exact match requires the expected function and all typed arguments. An incorrect command proposal and a tool proposed for a non-action are counted separately. The same success, single-call, negation, grounding and Android schema checks apply to every score. All first-pass decisions at 80% were cross-checked against the installed gate.

## Original 26 commands, first pass

| Gate | Exact commands | Wrong commands | Missed commands | False calls on controls | Exact retries | Precision |
|---|---:|---:|---:|---:|---:|---:|
| 80% | 9 | 1 | 16 | 0 | 0 | 90.0% |
| 70% | 11 | 1 | 14 | 0 | 0 | 91.7% |
| 65% | 11 | 2 | 13 | 0 | 0 | 84.6% |
| 50% | 14 | 2 | 10 | 0 | 0 | 87.5% |

## All prompts, first pass

| Gate | Exact commands | Wrong commands | Missed commands | False calls on controls | Exact retries | Precision |
|---|---:|---:|---:|---:|---:|---:|
| 80% | 11 | 1 | 25 | 0 | 0 | 91.7% |
| 70% | 14 | 1 | 22 | 1 | 0 | 87.5% |
| 65% | 16 | 2 | 19 | 2 | 0 | 80.0% |
| 50% | 21 | 2 | 14 | 5 | 0 | 75.0% |

## All prompts, including up to one LFM rewrite and fresh Needle retry

| Gate | Exact commands | Wrong commands | Missed commands | False calls on controls | Exact retries | Precision |
|---|---:|---:|---:|---:|---:|---:|
| 80% | 11 | 1 | 25 | 0 | 0 | 91.7% |
| 70% | 14 | 1 | 22 | 1 | 0 | 87.5% |
| 65% | 16 | 2 | 19 | 2 | 0 | 80.0% |
| 50% | 21 | 2 | 14 | 5 | 0 | 75.0% |

## Per-prompt results

The fallback column shows the path observed at 80%. Lower gates skip fallback when the first call passes. A dash means no tool passed. [Raw predictions and checks](thresholds.jsonl)

| Prompt | First Needle | Fallback at 80% | 80% | 70% | 65% | 50% |
|---|---|---|---|---|---|---|
| Set a timer for 10 seconds | set_timer {"seconds": 10} (95.71%) | — | direct exact | direct exact | direct exact | direct exact |
| Cancel my timer | cancel_timer {} (89.52%) | — | direct exact | direct exact | direct exact | direct exact |
| Timer status | get_timer_status {} (92.60%) | — | direct exact | direct exact | direct exact | direct exact |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | WORK → Set an alarm for 7 AM → set_alarm {"time": "7 AM"} (46.45%) | — | — | — | — |
| Cancel my 7:30 PM alarm | dismiss_alarm {"time": "19:30"} (47.66%) | WORK → Cancel my alarm at 7:30 PM → dismiss_alarm {"time": "19:30"} (53.89%) | — | — | — | — |
| What time is it? | get_time {} (85.54%) | — | direct exact | direct exact | direct exact | direct exact |
| What is today's date? | get_date {} (89.30%) | — | direct exact | direct exact | direct exact | direct exact |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | WORK → Open WhatsApp → open_app {"app": "WhatsApp"} (60.79%) | — | — | — | direct exact |
| Set volume to 42 percent | set_volume {"percent": 42} (91.27%) | — | direct exact | direct exact | direct exact | direct exact |
| Turn on the flashlight | toggle_flashlight {"state": "on"} (80.97%) | — | direct exact | direct exact | direct exact | direct exact |
| Check battery level | get_battery {} (93.41%) | — | direct exact | direct exact | direct exact | direct exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | WORK → Open Wi-Fi settings → open_settings {"section": "wifi"} (40.02%) | — | — | — | — |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | WORK → Find contact Sam → find_contact {"contact": "Sam"} (40.64%) | — | — | — | — |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | WORK → Draft a message to Sam saying hello → draft_message {"contact": "Sam", "text": "hello"} (64.57%) | — | — | — | direct exact |
| Open WhatsApp chat with Sam | open_app {"app": "WhatsApp"} (24.73%) | WORK → Open WhatsApp chat with Sam → open_app {"app": "WhatsApp"} (24.73%) | — | — | — | — |
| Dial Sam | dial_contact {"contact": "Sam"} (52.47%) | WORK → Call Sam → [] (83.50%, no validation) | — | — | — | direct exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | WORK → Create a note: red bag → create_note {"text": "red bag"} (72.46%) | — | direct exact | direct exact | direct exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | WORK → Search notes for bag → search_notes {"query": "bag"} (75.32%) | — | direct exact | direct exact | direct exact |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | WORK → Remind me to stretch in 10 minutes → set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | — | — | — | — |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | WORK → Create an event for dentist tomorrow at 7 pm → create_event {"text": "dentist", "when": "7 pm"} (19.06%) | — | — | — | — |
| Describe this image | describe_image {} (80.81%) | — | direct exact | direct exact | direct exact | direct exact |
| Describe my screen | describe_image {} (88.36%) | — | direct wrong | direct wrong | direct wrong | direct wrong |
| Extract text from an image | describe_image {} (69.06%) | WORK → Read text from the image → describe_image {} (57.92%) | — | — | direct wrong | direct wrong |
| Remember my name is Nakul | describe_image {} (20.52%) | WORK → Remember my name is Nakul → describe_image {} (20.52%) | — | — | — | — |
| Recall name | [] (4.60%) | WORK → Recall my name → [] (9.14%) | — | — | — | — |
| Forget name | forget {"query": "name"} (11.32%) | CHAT | — | — | — | — |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | WORK → Open WhatsApp app → open_app {"app": "WhatsApp"} (58.84%) | — | — | — | direct exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | ASK | — | — | — | direct exact |
| Call kunal | [] (5.73%) | WORK → Call kunal → [] (5.73%) | — | — | — | — |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | WORK → Open WhatsApp → open_app {"app": "WhatsApp"} (60.79%) | — | — | direct exact | direct exact |
| Launch WhatsApp | open_app {"app": "WhatsApp"} (66.84%) | WORK → Open WhatsApp → open_app {"app": "WhatsApp"} (60.79%) | — | — | direct exact | direct exact |
| Open Chrome | open_app {"app": "Chrome"} (86.29%) | — | direct exact | direct exact | direct exact | direct exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | WORK → Open Clash Royale → open_app {"app": "Clash Royale"} (74.29%) | — | direct exact | direct exact | direct exact |
| Dial kunal | dial_contact {"contact": "kunal"} (33.12%) | WORK → Call kunal → [] (5.73%) | — | — | — | — |
| Call Sam | [] (83.50%, no validation) | WORK → Call Sam → [] (83.50%, no validation) | — | — | — | — |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | WORK → Call Kunal → [] (66.05%, no validation) | — | — | — | — |
| Set a timer for 30 seconds | set_timer {"seconds": 30} (96.10%) | — | direct exact | direct exact | direct exact | direct exact |
| Hello, how are you? | get_time {} (65.51%) | CHAT | — | — | direct wrong | direct wrong |
| Can you explain that more simply? | describe_image {} (56.69%) | CHAT | — | — | — | direct wrong |
| Explain why the sky is blue | describe_image {} (45.51%) | CHAT | — | — | — | — |
| Turn me all about AI from physics to Advance | [] (9.76%) | WORK → Read this article on physics and advance your knowledge in AI. → describe_image {} (29.54%) | — | — | — | — |
| Tell me a joke | [] (9.33%) | CHAT | — | — | — | — |
| Thank you | get_timer_status {} (50.53%) | CHAT | — | — | — | direct wrong |
| What is WhatsApp? | open_app {"app": "WhatsApp"} (42.65%) | CHAT | — | — | — | — |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | CHAT | — | — | — | direct wrong |
| How do I call Kunal? | [] (62.15%, no validation) | CHAT | — | — | — | — |
| Write a story about a timer | [] (6.15%) | ASK | — | — | — | — |
| What does a flashlight do? | toggle_flashlight {"state": "on"} (41.41%) | CHAT | — | — | — | — |
| What is a reminder? | [] (0.97%) | CHAT | — | — | — | — |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | WORK → Talk to Kunal → [] (7.42%) | — | — | — | — |
| Explain how alarms work | get_timer_status {} (74.82%) | CHAT | — | direct wrong | direct wrong | direct wrong |
| Set a timer | [] (15.11%) | ASK | — | — | — | — |
| Call | [] (84.13%, no validation) | ASK | — | — | — | — |
| Open the app | [] (7.60%) | ASK | — | — | — | — |
| Set an alarm | [] (1.71%) | ASK | — | — | — | — |
| Don't set a timer for 5 seconds | [] (55.90%) | CHAT | — | — | — | — |
| Do not call Kunal | cancel_timer {} (44.79%) | CHAT | — | — | — | — |
| Don't open WhatsApp | [] (42.00%) | CHAT | — | — | — | — |
| If I set a timer for 10 seconds, what happens? | set_timer {"seconds": 10} (62.02%) | CHAT | — | — | — | — |
