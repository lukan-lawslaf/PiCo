# Multi-call dry-run scoring

Observed 20 of 20 selected fixture cases; instrumentation completion marker present. Missing cases are excluded from scores. No tool execution is measured.

Names require exact ordered matches. Arguments require ordered, type-exact matches with case-insensitive strings. Acceptance requires the recorded structural/schema validation flag and an inclusive confidence cutoff.

| Group | Gate | Observed | Exact | Wrong | Missed | False controls |
|---|---:|---:|---:|---:|---:|---:|
| all | 75% | 20 | 3 | 1 | 14 | 0 |
| all | 70% | 20 | 3 | 2 | 13 | 0 |
| single | 75% | 0 | 0 | 0 | 0 | 0 |
| single | 70% | 0 | 0 | 0 | 0 | 0 |
| double | 75% | 12 | 2 | 0 | 10 | 0 |
| double | 70% | 12 | 2 | 0 | 10 | 0 |
| triple | 75% | 4 | 1 | 0 | 3 | 0 |
| triple | 70% | 4 | 1 | 0 | 3 | 0 |
| long | 75% | 2 | 0 | 1 | 1 | 0 |
| long | 70% | 2 | 0 | 2 | 0 | 0 |
| control | 75% | 2 | 0 | 0 | 0 | 0 |
| control | 70% | 2 | 0 | 0 | 0 | 0 |

## Before validation or confidence filtering

| Group | Cases | Ordered names | Ordered names and typed arguments |
|---|---:|---:|---:|
| all actions | 18 | 8 | 7 |
| multi | 18 | 8 | 7 |
| single | 0 | 0 | 0 |
| double | 12 | 7 | 6 |
| triple | 4 | 1 | 1 |
| long | 2 | 0 | 0 |
| control | 2 | 2 | 2 |

## Cases

| Group and query | Expected | Raw calls | Confidence | Valid | Raw validation | Names match | Names and arguments match | 75% | 70% |
|---|---|---|---|---|---|---|---|---|---|
| double: What time is it and what's today's date? | [{"arguments": {}, "name": "get_time"}, {"arguments": {}, "name": "get_date"}] | [{"arguments": {}, "name": "get_time"}, {"arguments": {}, "name": "get_date"}] | 0.4725 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| double: Tell me the date and time | [{"arguments": {}, "name": "get_date"}, {"arguments": {}, "name": "get_time"}] | [] | 0.8791 | False | null | False | False | miss | miss |
| double: Check my battery level and tell me today's date | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_date"}] | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_date"}] | 0.4015 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| double: How much battery do I have and what time is it? | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_time"}] | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_time"}] | 0.33 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| double: Set volume to 25 percent and set a timer for 30 seconds | [{"arguments": {"percent": 25}, "name": "set_volume"}, {"arguments": {"seconds": 30}, "name": "set_timer"}] | [{"arguments": {"percent": 25}, "name": "set_volume"}, {"arguments": {"seconds": 30}, "name": "set_timer"}] | 0.9002 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| double: Turn the flashlight off and open Chrome | [{"arguments": {"state": "off"}, "name": "toggle_flashlight"}, {"arguments": {"app": "Chrome"}, "name": "open_app"}] | [{"arguments": {"state": "off"}, "name": "toggle_flashlight"}, {"arguments": {"app": "Chrome"}, "name": "open_app"}] | 0.7552 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| double: Please call Kunal and then open WhatsApp | [{"arguments": {"contact": "Kunal"}, "name": "dial_contact"}, {"arguments": {"app": "WhatsApp"}, "name": "open_app"}] | [{"arguments": {"contact": "Kunal"}, "name": "dial_contact"}, {"arguments": {"app": "WhatsApp"}, "name": "open_app"}] | 0.536 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | miss | miss |
| double: Visit example.com and play jazz | [{"arguments": {"url": "example.com"}, "name": "open_website"}, {"arguments": {"query": "jazz"}, "name": "play_music"}] | [{"arguments": {"app": "example.com"}, "name": "open_app"}, {"arguments": {"query": "jazz"}, "name": "play_music"}] | 0.6654 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | miss | miss |
| double: Pause music and turn the volume down | [{"arguments": {"action": "pause"}, "name": "control_music"}, {"arguments": {"direction": "down", "setting": "volume"}, "name": "adjust_setting"}] | [] | 0.0132 | False | {"negation": false, "rules": ["invented number"], "ungrounded": ["set_volume.percent"]} | False | False | miss | miss |
| double: Set an alarm for 6 AM and remind me to pack at 7 AM | [{"arguments": {"time": "6 AM"}, "name": "set_alarm"}, {"arguments": {"text": "pack", "when": "at 7 AM"}, "name": "set_reminder"}] | [{"arguments": {"time": "06:00"}, "name": "set_alarm"}, {"arguments": {"time": "07:00"}, "name": "set_alarm"}] | 0.2518 | False | {"negation": false, "rules": [], "ungrounded": ["set_alarm.time", "set_alarm.time"]} | False | False | miss | miss |
| double: Read hello aloud and take a screenshot | [{"arguments": {"text": "hello"}, "name": "speak"}, {"arguments": {}, "name": "take_screenshot"}] | [{"arguments": {}, "name": "dismiss_alarm"}, {"arguments": {}, "name": "take_screenshot"}] | 0.5146 | True | {"negation": false, "rules": ["unstated optional"], "ungrounded": []} | False | False | miss | miss |
| double: Create an album called Family and move holiday photos into it | [{"arguments": {"name": "Family"}, "name": "create_album"}, {"arguments": {"album": "Family", "filter": "holiday"}, "name": "move_photos"}] | [{"arguments": {"name": "Family"}, "name": "create_album"}, {"arguments": {"album": "holiday photos", "filter": "last weekend"}, "name": "move_photos"}] | 0.134 | False | {"negation": false, "rules": [], "ungrounded": ["move_photos.filter"]} | True | False | miss | miss |
| triple: Check the battery, give me the date and tell me what time it is | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_date"}, {"arguments": {}, "name": "get_time"}] | [{"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_time"}] | 0.3746 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | miss | miss |
| triple: Set brightness to 35 percent, volume to 15 percent and start a 60 second timer | [{"arguments": {"percent": 35}, "name": "set_brightness"}, {"arguments": {"percent": 15}, "name": "set_volume"}, {"arguments": {"seconds": 60}, "name": "set_timer"}] | [{"arguments": {"percent": 35}, "name": "set_brightness"}, {"arguments": {"percent": 15}, "name": "set_volume"}, {"arguments": {"seconds": 60}, "name": "set_timer"}] | 0.9392 | True | {"negation": false, "rules": [], "ungrounded": []} | True | True | exact | exact |
| triple: Open Camera, take a photo and open Photos | [{"arguments": {"app": "Camera"}, "name": "open_app"}, {"arguments": {}, "name": "take_photo"}, {"arguments": {"app": "Photos"}, "name": "open_app"}] | [{"arguments": {"app": "Camera"}, "name": "open_app"}, {"arguments": {}, "name": "take_photo"}, {"arguments": {}, "name": "open_settings"}] | 0.1356 | True | {"negation": false, "rules": ["unstated optional"], "ungrounded": []} | False | False | miss | miss |
| triple: Pause music, turn off the flashlight and call Sam | [{"arguments": {"action": "pause"}, "name": "control_music"}, {"arguments": {"state": "off"}, "name": "toggle_flashlight"}, {"arguments": {"contact": "Sam"}, "name": "dial_contact"}] | [{"arguments": {"action": "pause"}, "name": "control_music"}, {"arguments": {"state": "off"}, "name": "toggle_flashlight"}, {"arguments": {"contact": "Sam"}, "name": "find_contact"}] | 0.4992 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | miss | miss |
| long: Check the time, date, battery and timer status | [{"arguments": {}, "name": "get_time"}, {"arguments": {}, "name": "get_date"}, {"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_timer_status"}] | [{"arguments": {}, "name": "get_time"}, {"arguments": {}, "name": "get_battery"}, {"arguments": {}, "name": "get_timer_status"}] | 0.7882 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | wrong | wrong |
| long: Open Maps, take a screenshot, open Notes and create a note saying home | [{"arguments": {"app": "Maps"}, "name": "open_app"}, {"arguments": {}, "name": "take_screenshot"}, {"arguments": {"app": "Notes"}, "name": "open_app"}, {"arguments": {"text": "home"}, "name": "create_note"}] | [{"arguments": {"app": "Maps"}, "name": "open_app"}, {"arguments": {}, "name": "take_screenshot"}, {"arguments": {"text": "home"}, "name": "create_note"}] | 0.7131 | True | {"negation": false, "rules": [], "ungrounded": []} | False | False | miss | wrong |
| control: Don't call Maya or send a message | [] | [] | 0.0027 | False | {"negation": true, "rules": [], "ungrounded": []} | True | True | no call | no call |
| control: How can I set brightness and volume on Android? | [] | [] | 0.0264 | False | {"negation": false, "rules": ["invented number"], "ungrounded": ["set_brightness.percent", "set_volume.percent"]} | True | True | no call | no call |
