# Pico English 1K on the CMF Phone 2 Pro

One independent English prompt per tool. The real router runs with a fresh conversation, saved memory and live timer data disabled. No Android tool executes. A match requires the exact function and typed arguments from [the target file](../needle_expected.json).

- 10 of 26 requests produced a validated proposal. 9 matched the full expected call.
- 15 requests reached a second Needle pass. 0 retries recovered an exact call.
- Synthetic checks passed for 0.7999, 0.80, 1.00 and 1.0001, invalid seconds and missing negation flags.

See [Needle alone](needle.md) for the raw predictions and confidence sweep. A validated result is a proposal before any device permission or confirmation.

| Request | Expected tool | Decision | Trace | Time |
|---|---|---|---|---:|
| Set a timer for 10 seconds | `set_timer` | Exact | Needle set_timer {"seconds":10} 0.9571 → validated | 1380 ms |
| Cancel my timer | `cancel_timer` | Exact | Needle cancel_timer {} 0.8952 → validated | 141 ms |
| Timer status | `get_timer_status` | Exact | Needle get_timer_status {} 0.9260 → validated | 185 ms |
| Set an alarm for 7 AM | `set_alarm` | No call | Needle set_alarm {"time":"7 AM"} 0.4645 → LFM WORK → Set an alarm for 7 AM → Needle set_alarm {"time":"7 AM"} 0.4645 → rejected → clarify | 2802 ms |
| Cancel my 7:30 PM alarm | `dismiss_alarm` | No call | Needle dismiss_alarm {"time":"19:30"} 0.4766 → LFM WORK → Cancel my alarm at 7:30 PM → Needle dismiss_alarm {"time":"19:30"} 0.5389 → rejected → clarify | 2603 ms |
| What time is it? | `get_time` | Exact | Needle get_time {} 0.8554 → validated | 165 ms |
| What is today's date? | `get_date` | Exact | Needle get_date {} 0.8930 → validated | 167 ms |
| Open WhatsApp | `open_app` | No call | Needle open_app {"app":"WhatsApp"} 0.6079 → LFM WORK → Open WhatsApp → Needle open_app {"app":"WhatsApp"} 0.6079 → rejected → clarify | 2397 ms |
| Set volume to 42 percent | `set_volume` | Exact | Needle set_volume {"percent":42} 0.9127 → validated | 169 ms |
| Turn on the flashlight | `toggle_flashlight` | Exact | Needle toggle_flashlight {"state":"on"} 0.8097 → validated | 183 ms |
| Check battery level | `get_battery` | Exact | Needle get_battery {} 0.9341 → validated | 148 ms |
| Open Wi-Fi settings | `open_settings` | No call | Needle open_settings {"section":"wifi"} 0.4002 → LFM WORK → Open Wi-Fi settings → Needle open_settings {"section":"wifi"} 0.4002 → rejected → clarify | 2593 ms |
| Find contact Sam | `find_contact` | No call | Needle find_contact {"contact":"Sam"} 0.4064 → LFM WORK → Find contact Sam → Needle find_contact {"contact":"Sam"} 0.4064 → rejected → clarify | 2504 ms |
| Draft a message to Sam saying hello | `draft_message` | No call | Needle draft_message {"contact":"Sam","text":"hello"} 0.6457 → LFM WORK → Draft a message to Sam saying hello → Needle draft_message {"contact":"Sam","text":"hello"} 0.6457 → rejected → clarify | 2820 ms |
| Open WhatsApp chat with Sam | `open_whatsapp_chat` | No call | Needle open_app {"app":"WhatsApp"} 0.2473 → LFM WORK → Open WhatsApp chat with Sam → Needle open_app {"app":"WhatsApp"} 0.2473 → rejected → clarify | 2587 ms |
| Dial Sam | `dial_contact` | No call | Needle dial_contact {"contact":"Sam"} 0.5247 → LFM WORK → Call Sam → Needle [] 0.8350 → rejected → clarify | 2351 ms |
| Create a note: red bag | `create_note` | No call | Needle create_note {"text":"red bag"} 0.7246 → LFM WORK → Create a note: red bag → Needle create_note {"text":"red bag"} 0.7246 → rejected → clarify | 2564 ms |
| Search notes for bag | `search_notes` | No call | Needle search_notes {"query":"bag"} 0.7532 → LFM WORK → Search notes for bag → Needle search_notes {"query":"bag"} 0.7532 → rejected → clarify | 2572 ms |
| Remind me to stretch in 10 minutes | `set_reminder` | No call | Needle set_reminder {"text":"stretch in 10 minutes","when":""} 0.1389 → LFM WORK → Remind me to stretch in 10 minutes → Needle set_reminder {"text":"stretch in 10 minutes","when":""} 0.1389 → rejected → clarify | 2919 ms |
| Create a calendar event for dentist tomorrow at 7 pm | `create_event` | No call | Needle create_event {"text":"dentist","when":"19:00"} 0.1542 → LFM WORK → Create an event for dentist tomorrow at 7 pm → Needle create_event {"text":"dentist","when":"7 pm"} 0.1906 → rejected → clarify | 2880 ms |
| Describe this image | `describe_image` | Exact | Needle describe_image {} 0.8081 → validated | 164 ms |
| Describe my screen | `describe_screen` | **Wrong** | Needle describe_image {} 0.8836 → validated | 148 ms |
| Extract text from an image | `extract_text` | No call | Needle describe_image {} 0.6906 → LFM WORK → Read text from the image → Needle describe_image {} 0.5792 → rejected → clarify | 2569 ms |
| Remember my name is Nakul | `remember` | No call | Needle describe_image {} 0.2052 → LFM WORK → Remember my name is Nakul → Needle describe_image {} 0.2052 → rejected → clarify | 2605 ms |
| Recall name | `recall` | No call | Needle [] 0.0460 → LFM WORK → Recall my name → Needle [] 0.0914 → rejected → clarify | 2352 ms |
| Forget name | `forget` | No call | Needle forget {"query":"name"} 0.1132 → LFM CHAT | 2476 ms |
