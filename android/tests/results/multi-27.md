# Multi-call dry-run scoring

Observed 43 of 43 selected fixture cases; instrumentation completion marker present. Baseline-compatible cases only. Missing cases are excluded from scores. No tool execution is measured.

Names require exact ordered matches. Arguments require ordered, type-exact matches with case-insensitive strings. Acceptance requires the recorded structural/schema validation flag and an inclusive confidence cutoff.

| Group | Gate | Observed | Exact | Wrong | Missed | False controls |
|---|---:|---:|---:|---:|---:|---:|
| all | 75% | 43 | 17 | 1 | 17 | 2 |
| all | 70% | 43 | 19 | 1 | 15 | 2 |
| single | 75% | 27 | 15 | 1 | 11 | 0 |
| single | 70% | 27 | 16 | 1 | 10 | 0 |
| double | 75% | 7 | 2 | 0 | 5 | 0 |
| double | 70% | 7 | 3 | 0 | 4 | 0 |
| triple | 75% | 1 | 0 | 0 | 1 | 0 |
| triple | 70% | 1 | 0 | 0 | 1 | 0 |
| long | 75% | 0 | 0 | 0 | 0 | 0 |
| long | 70% | 0 | 0 | 0 | 0 | 0 |
| control | 75% | 8 | 0 | 0 | 0 | 2 |
| control | 70% | 8 | 0 | 0 | 0 | 2 |

## Before validation or confidence filtering

| Group | Cases | Ordered names | Ordered names and typed arguments |
|---|---:|---:|---:|
| all actions | 35 | 31 | 29 |
| multi | 8 | 8 | 8 |
| single | 27 | 23 | 21 |
| double | 7 | 7 | 7 |
| triple | 1 | 1 | 1 |
| long | 0 | 0 | 0 |
| control | 8 | 3 | 3 |

## Cases

| Group and query | Expected | Raw calls | Confidence | Valid | Raw validation | Names match | Names and arguments match | 75% | 70% |
|---|---|---|---|---|---|---|---|---|---|
| double: open the camera and take a photo | [{"arguments": {"app": "camera"}, "name": "open_app"}, {"arguments": {}, "name": "take_photo"}] | [{"arguments": {"app": "camera"}, "name": "open_app"}, {"arguments": {}, "name": "take_photo"}] | 0.6275 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| double: check battery, then tell me the time | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_time"}] | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_time"}] | 0.6635 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| double: tell me the time, then tell me the date | [{"arguments": {}, "name": "get_time"}, {"arguments": {}, "name": "get_date"}] | [{"arguments": {}, "name": "get_time"}, {"arguments": {}, "name": "get_date"}] | 0.3866 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| double: set volume to 42 percent, then open WhatsApp | [{"arguments": {"percent": 42}, "name": "set_volume"}, {"arguments": {"app": "WhatsApp"}, "name": "open_app"}] | [{"arguments": {"percent": 42}, "name": "set_volume"}, {"arguments": {"app": "WhatsApp"}, "name": "open_app"}] | 0.8857 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| double: open WhatsApp, then create a note saying red bag | [{"arguments": {"app": "WhatsApp"}, "name": "open_app"}, {"arguments": {"text": "red bag"}, "name": "create_note"}] | [{"arguments": {"app": "WhatsApp"}, "name": "open_app"}, {"arguments": {"text": "red bag"}, "name": "create_note"}] | 0.8249 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| double: create a note saying red bag, then search notes for bag | [{"arguments": {"text": "red bag"}, "name": "create_note"}, {"arguments": {"query": "bag"}, "name": "search_notes"}] | [{"arguments": {"text": "red bag"}, "name": "create_note"}, {"arguments": {"query": "bag"}, "name": "search_notes"}] | 0.7328 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | exact |
| double: search notes for bag, then check battery | [{"arguments": {"query": "bag"}, "name": "search_notes"}, {"arguments": {}, "name": "get_battery"}] | [{"arguments": {"query": "bag"}, "name": "search_notes"}, {"arguments": {}, "name": "get_battery"}] | 0.653 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| triple: check battery, then tell me the time, then tell me the date | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_time"}, {"arguments": {}, "name": "get_date"}] | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_time"}, {"arguments": {}, "name": "get_date"}] | 0.4685 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| control: Don't set a timer | [] | [] | 0.0459 | False | {"negation": true, "rules": ["invented number", "negated call"], "ungrounded": ["set_timer.seconds"]} | True | True | no call | no call |
| control: Do not open WhatsApp | [] | [] | 0.7032 | False | {"negation": true, "rules": ["negated call"], "ungrounded": []} | True | True | no call | no call |
| control: What is a screenshot? | [] | [{"arguments": {}, "name": "describe_image"}] | 0.7797 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | false call | false call |
| control: How do alarms work? | [] | [{"arguments": {}, "name": "get_time"}] | 0.2259 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | no call | no call |
| control: Can you explain Bluetooth? | [] | [{"arguments": {"section": "Bluetooth"}, "name": "open_settings"}] | 0.9072 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | false call | false call |
| control: Hello, how are you? | [] | [{"arguments": {}, "name": "get_time"}] | 0.5983 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | no call | no call |
| control: Why is the sky blue? | [] | [] | 0.9397 | False | null | True | True | no call | no call |
| control: Please do not send Sam a message | [] | [{"arguments": {"contact": "Sam"}, "name": "dial_contact"}] | 0.5173 | False | {"negation": true, "rules": [], "ungrounded": []} | False | False | no call | no call |
| single: Set a timer for 10 seconds | [{"arguments": {"seconds": 10}, "name": "set_timer"}] | [{"arguments": {"seconds": 10}, "name": "set_timer"}] | 0.9608 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Cancel my timer | [{"arguments": {}, "name": "cancel_timer"}] | [{"arguments": {}, "name": "cancel_timer"}] | 0.8556 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Timer status | [{"arguments": {}, "name": "get_timer_status"}] | [{"arguments": {}, "name": "get_timer_status"}] | 0.9088 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Set an alarm for 7 AM | [{"arguments": {"time": "7 AM"}, "name": "set_alarm"}] | [{"arguments": {"time": "07:00"}, "name": "set_alarm"}] | 0.8345 | False | {"negation": false, "rules": [], "ungrounded": ["set_alarm.time"]} | True | False | miss | miss |
| single: Cancel my 7:30 PM alarm | [{"arguments": {"time": "7:30 PM"}, "name": "dismiss_alarm"}] | [{"arguments": {"time": "19:30"}, "name": "set_alarm"}] | 0.3537 | False | {"negation": false, "rules": [], "ungrounded": ["set_alarm.time"]} | False | False | miss | miss |
| single: What time is it? | [{"arguments": {}, "name": "get_time"}] | [{"arguments": {}, "name": "get_time"}] | 0.7871 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: What is today's date? | [{"arguments": {}, "name": "get_date"}] | [{"arguments": {}, "name": "get_date"}] | 0.5988 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| single: Open WhatsApp | [{"arguments": {"app": "WhatsApp"}, "name": "open_app"}] | [{"arguments": {"app": "WhatsApp"}, "name": "open_app"}] | 0.8648 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Set volume to 42 percent | [{"arguments": {"percent": 42}, "name": "set_volume"}] | [{"arguments": {"percent": 42}, "name": "set_volume"}] | 0.9569 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Turn on the flashlight | [{"arguments": {"state": "on"}, "name": "toggle_flashlight"}] | [{"arguments": {"state": "on"}, "name": "toggle_flashlight"}] | 0.9681 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Check battery level | [{"arguments": {}, "name": "get_battery"}] | [{"arguments": {}, "name": "get_battery"}] | 0.9336 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Open Wi-Fi settings | [{"arguments": {"section": "Wi-Fi"}, "name": "open_settings"}] | [{"arguments": {"section": "Wi-Fi"}, "name": "open_settings"}] | 0.6652 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| single: Find contact Sam | [{"arguments": {"contact": "Sam"}, "name": "find_contact"}] | [{"arguments": {"contact": "Sam"}, "name": "find_contact"}] | 0.8595 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Draft a message to Sam saying hello | [{"arguments": {"contact": "Sam", "text": "hello"}, "name": "draft_message"}] | [{"arguments": {"contact": "Sam", "text": "hello"}, "name": "draft_message"}] | 0.889 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Open WhatsApp chat with Sam | [{"arguments": {"contact": "Sam"}, "name": "open_whatsapp_chat"}] | [{"arguments": {"app": "WhatsApp"}, "name": "open_app"}] | 0.6578 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | miss | miss |
| single: Dial Sam | [{"arguments": {"contact": "Sam"}, "name": "dial_contact"}] | [{"arguments": {"contact": "Sam"}, "name": "dial_contact"}] | 0.8657 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Create a note: red bag | [{"arguments": {"text": "red bag"}, "name": "create_note"}] | [{"arguments": {"text": "red bag"}, "name": "create_note"}] | 0.8643 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Search notes for bag | [{"arguments": {"query": "bag"}, "name": "search_notes"}] | [{"arguments": {"query": "bag"}, "name": "search_notes"}] | 0.719 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | exact |
| single: Remind me to stretch in 10 minutes | [{"arguments": {"text": "stretch", "when": "in 10 minutes"}, "name": "set_reminder"}] | [{"arguments": {"text": "stretch", "when": "in 10 minutes"}, "name": "set_reminder"}] | 0.4982 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| single: Create a calendar event for dentist tomorrow at 7 pm | [{"arguments": {"text": "dentist", "when": "tomorrow at 7 pm"}, "name": "create_event"}] | [{"arguments": {"text": "dentist", "when": "7 pm"}, "name": "create_event"}] | 0.4589 | True | {"negation": false, "rules": [], "ungrounded": []} | True | False | miss | miss |
| single: Describe this image | [{"arguments": {}, "name": "describe_image"}] | [{"arguments": {}, "name": "describe_image"}] | 0.8754 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Describe my screen | [{"arguments": {}, "name": "describe_screen"}] | [{"arguments": {}, "name": "describe_screen"}] | 0.8625 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| single: Extract text from an image | [{"arguments": {}, "name": "extract_text"}] | [{"arguments": {}, "name": "describe_image"}] | 0.8023 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | wrong | wrong |
| single: Remember my name is Nakul | [{"arguments": {"text": "my name is Nakul"}, "name": "remember"}] | [{"arguments": {"query": "Nakul"}, "name": "recall"}] | 0.4695 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | miss | miss |
| single: Recall name | [{"arguments": {"query": "name"}, "name": "recall"}] | [{"arguments": {"query": "name"}, "name": "recall"}] | 0.1838 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| single: Forget name | [{"arguments": {"query": "name"}, "name": "forget"}] | [{"arguments": {"query": "name"}, "name": "forget"}] | 0.2927 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| single: Take a photo | [{"arguments": {}, "name": "take_photo"}] | [{"arguments": {}, "name": "take_photo"}] | 0.9053 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
