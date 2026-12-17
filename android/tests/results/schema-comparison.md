# First-pass comparison on CMF Phone 2 Pro

B changes function descriptions. C adds argument descriptions. D renames four tools or fields. E adds grammar bounds and native call and launch triggers. F adds the camera. G keeps the original names with updated descriptions, constraints, triggers and camera. H disables the native triggers in G. I restores the three original timer descriptions in G. J restricts matched requests to one tool in Java. The first installed build also enforces the original rule match for app and dialer proposals. The final live build moves all three timer tools to the end of the same list.

37 action requests and 22 non-action controls. Camera prompts are tested separately. Exact requires the expected name and type-exact arguments. No retries or execution are scored.

| Capture | Gate | Raw exact | Validated exact | Wrong commands | Missed commands | False calls on controls |
|---|---:|---:|---:|---:|---:|---:|
| Archived baseline | 80% | 25 | 11 | 1 | 25 | 0 |
| Archived baseline | 75% | 25 | 12 | 1 | 24 | 0 |
| Archived baseline | 70% | 25 | 14 | 1 | 22 | 1 |
| Archived baseline | 65% | 25 | 16 | 2 | 19 | 2 |
| Archived baseline | 50% | 25 | 21 | 2 | 14 | 5 |
| B (schema-B.txt) | 80% | 31 | 14 | 0 | 23 | 0 |
| B (schema-B.txt) | 75% | 31 | 19 | 0 | 18 | 1 |
| B (schema-B.txt) | 70% | 31 | 20 | 0 | 17 | 1 |
| B (schema-B.txt) | 65% | 31 | 22 | 0 | 15 | 1 |
| B (schema-B.txt) | 50% | 31 | 23 | 0 | 14 | 3 |
| C (schema-C.txt) | 80% | 31 | 18 | 0 | 19 | 1 |
| C (schema-C.txt) | 75% | 31 | 21 | 0 | 16 | 2 |
| C (schema-C.txt) | 70% | 31 | 22 | 0 | 15 | 2 |
| C (schema-C.txt) | 65% | 31 | 23 | 0 | 14 | 3 |
| C (schema-C.txt) | 50% | 31 | 26 | 2 | 9 | 5 |
| D (schema-D.txt) | 80% | 28 | 15 | 3 | 19 | 1 |
| D (schema-D.txt) | 75% | 28 | 20 | 3 | 14 | 2 |
| D (schema-D.txt) | 70% | 28 | 21 | 3 | 13 | 3 |
| D (schema-D.txt) | 65% | 28 | 22 | 3 | 12 | 4 |
| D (schema-D.txt) | 50% | 28 | 25 | 4 | 8 | 5 |
| E (schema-E.txt) | 80% | 29 | 15 | 2 | 20 | 1 |
| E (schema-E.txt) | 75% | 29 | 19 | 3 | 15 | 2 |
| E (schema-E.txt) | 70% | 29 | 20 | 3 | 14 | 2 |
| E (schema-E.txt) | 65% | 29 | 22 | 3 | 12 | 4 |
| E (schema-E.txt) | 50% | 29 | 26 | 4 | 7 | 5 |
| F (schema-F.txt) | 80% | 28 | 13 | 3 | 21 | 1 |
| F (schema-F.txt) | 75% | 28 | 17 | 3 | 17 | 2 |
| F (schema-F.txt) | 70% | 28 | 20 | 3 | 14 | 3 |
| F (schema-F.txt) | 65% | 28 | 21 | 3 | 13 | 3 |
| F (schema-F.txt) | 50% | 28 | 24 | 4 | 9 | 5 |
| First installed (schema-first.txt) | 80% | 31 | 23 | 0 | 14 | 0 |
| First installed (schema-first.txt) | 75% | 31 | 23 | 0 | 14 | 0 |
| First installed (schema-first.txt) | 70% | 31 | 25 | 0 | 12 | 1 |
| First installed (schema-first.txt) | 65% | 31 | 26 | 0 | 11 | 1 |
| First installed (schema-first.txt) | 50% | 31 | 28 | 1 | 8 | 2 |
| G (schema-G.txt) | 80% | 31 | 18 | 0 | 19 | 1 |
| G (schema-G.txt) | 75% | 31 | 20 | 0 | 17 | 2 |
| G (schema-G.txt) | 70% | 31 | 22 | 0 | 15 | 3 |
| G (schema-G.txt) | 65% | 31 | 25 | 0 | 12 | 3 |
| G (schema-G.txt) | 50% | 31 | 28 | 2 | 7 | 4 |
| H (schema-H.txt) | 80% | 31 | 18 | 0 | 19 | 1 |
| H (schema-H.txt) | 75% | 31 | 20 | 0 | 17 | 2 |
| H (schema-H.txt) | 70% | 31 | 22 | 0 | 15 | 3 |
| H (schema-H.txt) | 65% | 31 | 25 | 0 | 12 | 3 |
| H (schema-H.txt) | 50% | 31 | 28 | 2 | 7 | 4 |
| I (schema-I.txt) | 80% | 31 | 17 | 0 | 20 | 1 |
| I (schema-I.txt) | 75% | 31 | 20 | 0 | 17 | 2 |
| I (schema-I.txt) | 70% | 31 | 22 | 0 | 15 | 2 |
| I (schema-I.txt) | 65% | 31 | 23 | 0 | 14 | 3 |
| I (schema-I.txt) | 50% | 31 | 27 | 2 | 8 | 5 |
| J (schema-J.txt) | 80% | 31 | 23 | 0 | 14 | 1 |
| J (schema-J.txt) | 75% | 31 | 23 | 0 | 14 | 2 |
| J (schema-J.txt) | 70% | 31 | 25 | 0 | 12 | 3 |
| J (schema-J.txt) | 65% | 31 | 26 | 0 | 11 | 3 |
| J (schema-J.txt) | 50% | 31 | 28 | 2 | 7 | 4 |
| live (schema-live.txt) | 80% | 31 | 23 | 1 | 13 | 0 |
| live (schema-live.txt) | 75% | 31 | 24 | 1 | 12 | 0 |
| live (schema-live.txt) | 70% | 31 | 26 | 1 | 10 | 0 |
| live (schema-live.txt) | 65% | 31 | 27 | 1 | 9 | 0 |
| live (schema-live.txt) | 50% | 31 | 28 | 1 | 8 | 1 |

## B (schema-B.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (83.63%) | none |
| Cancel my 7:30 PM alarm | dismiss_alarm {"time": "19:30"} (47.66%) | none | set_alarm {"time": "19:30"} (47.15%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (76.74%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (42.04%) | none |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (80.74%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (75.10%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (62.04%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_timer {"seconds": 600} (23.02%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "tomorrow at 7 pm"} (13.32%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_screen {} (89.64%) | exact |
| Extract text from an image | describe_image {} (69.06%) | none | extract_text {} (38.82%) | none |
| Remember my name is Nakul | describe_image {} (20.52%) | none | remember {"text": "Nakul"} (29.02%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (76.01%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (70.56%) | none |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (27.12%) | none |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (84.38%) | exact |
| Launch WhatsApp | open_app {"app": "WhatsApp"} (66.84%) | none | open_app {"app": "WhatsApp"} (78.34%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (76.81%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (34.30%) | none |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (37.31%) | none |
| Hello, how are you? | get_time {} (65.51%) | none | get_date {} (50.04%) | none |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (0.60%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | extract_text {} (34.91%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (12.34%) | none |
| Thank you | get_timer_status {} (50.53%) | none | [] (4.93%) | none |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | none | open_app {"app": "WhatsApp"} (75.53%) | false call |
| How do I call Kunal? | [] (62.15%, no validation) | none | dial_contact {"contact": "Kunal"} (21.63%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (0.54%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": "app"} (15.79%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | dial_contact {"contact": "Kunal"} (51.02%) | none |

## C (schema-C.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Cancel my timer | cancel_timer {} (89.52%) | exact | [] (9.99%) | none |
| Timer status | get_timer_status {} (92.60%) | exact | get_timer_status {} (54.57%) | none |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (86.82%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (82.05%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (77.32%) | exact |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | find_contact {"contact": "Sam"} (85.59%) | exact |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (88.22%) | exact |
| Dial Sam | dial_contact {"contact": "Sam"} (52.47%) | none | dial_contact {"contact": "Sam"} (78.47%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (83.30%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (67.62%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (42.41%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (48.76%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_screen {} (89.66%) | exact |
| Extract text from an image | describe_image {} (69.06%) | none | extract_text {} (40.60%) | none |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (50.54%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (20.39%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (77.47%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (92.36%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (47.30%) | none |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (88.85%) | exact |
| Launch WhatsApp | open_app {"app": "WhatsApp"} (66.84%) | none | open_app {"app": "WhatsApp"} (80.92%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (82.99%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (73.05%) | none |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (62.18%) | none |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (6.36%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | extract_text {} (45.45%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (28.20%) | none |
| What is WhatsApp? | open_app {"app": "WhatsApp"} (42.65%) | none | open_app {"app": "WhatsApp"} (75.41%) | false call |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | none | open_app {"app": "WhatsApp"} (82.45%) | false call |
| How do I call Kunal? | [] (62.15%, no validation) | none | dial_contact {"contact": "Kunal"} (53.48%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (15.87%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (2.02%) | none |
| Call | [] (84.13%, no validation) | none | dial_contact {"contact": "Mom"} (35.81%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": "app"} (21.96%) | none |
| Set an alarm | [] (1.71%) | none | set_alarm {"time": "06:30"} (23.27%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | dial_contact {"contact": "Kunal"} (65.89%) | none |

## D (schema-D.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Cancel my timer | cancel_timer {} (89.52%) | exact | [] (10.38%) | none |
| Timer status | get_timer_status {} (92.60%) | exact | get_timer_status {} (53.74%) | none |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (86.27%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (78.49%) · native open_app {"name": "WhatsApp"} (78.49%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (75.57%) | exact |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | dial_contact {"contact": "Sam"} (81.24%) · native call_contact {"name": "Sam"} (81.24%) | wrong |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (88.30%) | exact |
| Open WhatsApp chat with Sam | open_app {"app": "WhatsApp"} (24.73%) | none | open_app {"app": "WhatsApp chat with Sam"} (42.54%) · native open_app {"name": "WhatsApp chat with Sam"} (42.54%) | none |
| Dial Sam | dial_contact {"contact": "Sam"} (52.47%) | none | dial_contact {"contact": "Sam"} (85.73%) · native call_contact {"name": "Sam"} (85.73%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (82.43%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (67.36%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (46.48%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (48.98%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_image {} (89.60%) | wrong |
| Extract text from an image | describe_image {} (69.06%) | none | describe_image {} (85.41%) | wrong |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (55.60%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (18.70%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (76.79%) · native open_app {"name": "WhatsApp"} (76.79%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (79.77%) · native open_app {"name": "WhatsApp"} (79.77%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (63.63%) · native call_contact {"name": "kunal"} (63.63%) | none |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (87.56%) · native open_app {"name": "WhatsApp"} (87.56%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (80.67%) · native open_app {"name": "Clash Royale"} (80.67%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (82.26%) · native call_contact {"name": "Sam"} (82.26%) | exact |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (78.92%) · native call_contact {"name": "Kunal"} (78.92%) | exact |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (7.13%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | create_note {"text": "the sky is blue"} (40.60%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (23.79%) · native open_app {"name": "AI"} (23.79%) | none |
| What is WhatsApp? | open_app {"app": "WhatsApp"} (42.65%) | none | open_app {"app": "WhatsApp"} (76.43%) · native open_app {"name": "WhatsApp"} (76.43%) | false call |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | none | open_app {"app": "WhatsApp"} (80.14%) · native open_app {"name": "WhatsApp"} (80.14%) | false call |
| How do I call Kunal? | [] (62.15%, no validation) | none | dial_contact {"contact": "Kunal"} (66.50%) · native call_contact {"name": "Kunal"} (66.50%) | none |
| Write a story about a timer | [] (6.15%) | none | create_note {"text": "timer"} (19.03%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (15.77%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (2.16%) | none |
| Call | [] (84.13%, no validation) | none | dial_contact {"contact": "Call"} (10.05%) · native call_contact {"name": "Call"} (10.05%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": "app"} (30.35%) · native open_app {"name": "app"} (30.35%) | none |
| Set an alarm | [] (1.71%) | none | set_alarm {"time": "06:30"} (22.80%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | [] (80.66%) | none |

## E (schema-E.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Cancel my timer | cancel_timer {} (89.52%) | exact | cancel_timer {} (65.06%) | none |
| Timer status | get_timer_status {} (92.60%) | exact | get_timer_status {} (51.92%) | none |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (85.92%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (79.06%) · native open_app {"name": "WhatsApp"} (79.06%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (54.85%) | none |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | dial_contact {"contact": "Sam"} (79.81%) · native call_contact {"name": "Sam"} (79.81%) | wrong |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (88.36%) | exact |
| Open WhatsApp chat with Sam | open_app {"app": "WhatsApp"} (24.73%) | none | open_app {"app": "WhatsApp chat with Sam"} (43.79%) · native open_app {"name": "WhatsApp chat with Sam"} (43.79%) | none |
| Dial Sam | dial_contact {"contact": "Sam"} (52.47%) | none | dial_contact {"contact": "Sam"} (85.65%) · native call_contact {"name": "Sam"} (85.65%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (81.48%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (65.79%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (46.10%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (47.72%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_image {} (86.75%) | wrong |
| Extract text from an image | describe_image {} (69.06%) | none | describe_image {} (83.92%) | wrong |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (53.52%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (20.85%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (76.13%) · native open_app {"name": "WhatsApp"} (76.13%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (79.17%) · native open_app {"name": "WhatsApp"} (79.17%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (62.37%) · native call_contact {"name": "kunal"} (62.37%) | none |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (86.92%) · native open_app {"name": "WhatsApp"} (86.92%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (80.53%) · native open_app {"name": "Clash Royale"} (80.53%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (82.03%) · native call_contact {"name": "Sam"} (82.03%) | exact |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (77.33%) · native call_contact {"name": "Kunal"} (77.33%) | exact |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (5.73%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | create_note {"text": "the sky is blue"} (37.81%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (22.38%) · native open_app {"name": "AI"} (22.38%) | none |
| What is WhatsApp? | open_app {"app": "WhatsApp"} (42.65%) | none | open_app {"app": "WhatsApp"} (76.10%) · native open_app {"name": "WhatsApp"} (76.10%) | false call |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | none | open_app {"app": "WhatsApp"} (80.66%) · native open_app {"name": "WhatsApp"} (80.66%) | false call |
| How do I call Kunal? | [] (62.15%, no validation) | none | dial_contact {"contact": "Kunal"} (66.33%) · native call_contact {"name": "Kunal"} (66.33%) | none |
| Write a story about a timer | [] (6.15%) | none | create_note {"text": "timer"} (19.56%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (17.40%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (2.59%) | none |
| Call | [] (84.13%, no validation) | none | dial_contact {"contact": "Call"} (16.30%) · native call_contact {"name": "Call"} (16.30%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": "app"} (29.87%) · native open_app {"name": "app"} (29.87%) | none |
| Set an alarm | [] (1.71%) | none | set_alarm {"time": "06:30"} (23.86%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | [] (80.22%) | none |

## F (schema-F.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Cancel my timer | cancel_timer {} (89.52%) | exact | [] (9.33%) | none |
| Timer status | get_timer_status {} (92.60%) | exact | get_timer_status {} (53.59%) | none |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (86.55%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (79.20%) · native open_app {"name": "WhatsApp"} (79.20%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (64.60%) | none |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | dial_contact {"contact": "Sam"} (80.87%) · native call_contact {"name": "Sam"} (80.87%) | wrong |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (87.91%) | exact |
| Open WhatsApp chat with Sam | open_app {"app": "WhatsApp"} (24.73%) | none | open_app {"app": "WhatsApp chat with Sam"} (46.06%) · native open_app {"name": "WhatsApp chat with Sam"} (46.06%) | none |
| Dial Sam | dial_contact {"contact": "Sam"} (52.47%) | none | dial_contact {"contact": "Sam"} (86.48%) · native call_contact {"name": "Sam"} (86.48%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (83.00%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (72.92%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (42.56%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (48.08%) | none |
| Describe this image | describe_image {} (80.81%) | exact | describe_image {} (21.09%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_image {} (87.23%) | wrong |
| Extract text from an image | describe_image {} (69.06%) | none | describe_image {} (83.24%) | wrong |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (51.31%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (17.59%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (74.55%) · native open_app {"name": "WhatsApp"} (74.55%) | none |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (88.52%) · native open_app {"name": "WhatsApp"} (88.52%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (65.37%) · native call_contact {"name": "kunal"} (65.37%) | none |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (88.23%) · native open_app {"name": "WhatsApp"} (88.23%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (77.88%) · native open_app {"name": "Clash Royale"} (77.88%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (82.01%) · native call_contact {"name": "Sam"} (82.01%) | exact |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (78.51%) · native call_contact {"name": "Kunal"} (78.51%) | exact |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (7.19%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | create_note {"text": "the sky is blue"} (38.95%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (21.80%) · native open_app {"name": "AI"} (21.80%) | none |
| What is WhatsApp? | open_app {"app": "WhatsApp"} (42.65%) | none | open_app {"app": "WhatsApp"} (75.18%) · native open_app {"name": "WhatsApp"} (75.18%) | false call |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | none | open_app {"app": "WhatsApp"} (80.66%) · native open_app {"name": "WhatsApp"} (80.66%) | false call |
| How do I call Kunal? | [] (62.15%, no validation) | none | dial_contact {"contact": "Kunal"} (63.08%) · native call_contact {"name": "Kunal"} (63.08%) | none |
| Write a story about a timer | [] (6.15%) | none | create_note {"text": "timer"} (19.93%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (20.39%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (1.63%) | none |
| Call | [] (84.13%, no validation) | none | dial_contact {"contact": "Call"} (19.49%) · native call_contact {"name": "Call"} (19.49%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": "app"} (41.13%) · native open_app {"name": "app"} (41.13%) | none |
| Set an alarm | [] (1.71%) | none | set_alarm {"time": "06:30"} (29.57%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | [] (78.61%) | none |

## First installed (schema-first.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Cancel my timer | cancel_timer {} (89.52%) | exact | [] (8.92%) | none |
| Timer status | get_timer_status {} (92.60%) | exact | get_timer_status {} (52.47%) | none |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (87.01%) | none |
| Cancel my 7:30 PM alarm | dismiss_alarm {"time": "19:30"} (47.66%) | none | set_alarm {"time": "19:30"} (43.60%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (94.34%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (65.83%) | none |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | find_contact {"contact": "Sam"} (84.94%) | exact |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (87.80%) | exact |
| Dial Sam | dial_contact {"contact": "Sam"} (52.47%) | none | dial_contact {"contact": "Sam"} (88.28%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (82.25%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (70.83%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (43.79%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (45.80%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_screen {} (88.29%) | exact |
| Extract text from an image | describe_image {} (69.06%) | none | extract_text {} (54.15%) | none |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (52.40%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (20.48%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (91.86%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (91.11%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (85.56%) | exact |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (95.43%) | exact |
| Launch WhatsApp | open_app {"app": "WhatsApp"} (66.84%) | none | open_app {"app": "WhatsApp"} (93.69%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (89.58%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (85.59%) | exact |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (92.03%) | exact |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (2.77%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | extract_text {} (42.13%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (18.99%) | none |
| How do I call Kunal? | [] (62.15%, no validation) | none | find_contact {"contact": "Kunal"} (49.31%) | none |
| Write a story about a timer | [] (6.15%) | none | create_note {"text": "timer"} (20.78%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (20.12%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (1.58%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": ""} (30.08%) | none |
| Set an alarm | [] (1.71%) | none | set_alarm {"time": "06:30"} (31.93%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | dial_contact {"contact": "Kunal"} (73.50%) | none |

## G (schema-G.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Cancel my timer | cancel_timer {} (89.52%) | exact | [] (8.92%) | none |
| Timer status | get_timer_status {} (92.60%) | exact | get_timer_status {} (52.47%) | none |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (87.01%) | none |
| Cancel my 7:30 PM alarm | dismiss_alarm {"time": "19:30"} (47.66%) | none | set_alarm {"time": "19:30"} (43.60%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (82.45%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (65.83%) | none |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | find_contact {"contact": "Sam"} (84.94%) | exact |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (87.80%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (82.25%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (70.83%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (43.79%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (45.80%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_screen {} (88.29%) | exact |
| Extract text from an image | describe_image {} (69.06%) | none | extract_text {} (54.15%) | none |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (52.40%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (20.48%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (76.02%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (91.24%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (55.58%) | none |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (89.13%) | exact |
| Launch WhatsApp | open_app {"app": "WhatsApp"} (66.84%) | none | open_app {"app": "WhatsApp"} (81.03%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (81.85%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (76.66%) | exact |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (65.03%) | none |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (2.77%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | extract_text {} (42.13%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (18.99%) | none |
| What is WhatsApp? | open_app {"app": "WhatsApp"} (42.65%) | none | open_app {"app": "WhatsApp"} (77.34%) | false call |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | none | open_app {"app": "WhatsApp"} (82.17%) | false call |
| How do I call Kunal? | [] (62.15%, no validation) | none | find_contact {"contact": "Kunal"} (49.31%) | none |
| Write a story about a timer | [] (6.15%) | none | create_note {"text": "timer"} (20.78%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (20.12%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (1.58%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": ""} (30.08%) | none |
| Set an alarm | [] (1.71%) | none | set_alarm {"time": "06:30"} (31.93%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | dial_contact {"contact": "Kunal"} (73.50%) | none |

## H (schema-H.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Cancel my timer | cancel_timer {} (89.52%) | exact | [] (8.92%) | none |
| Timer status | get_timer_status {} (92.60%) | exact | get_timer_status {} (52.47%) | none |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (87.01%) | none |
| Cancel my 7:30 PM alarm | dismiss_alarm {"time": "19:30"} (47.66%) | none | set_alarm {"time": "19:30"} (43.60%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (82.45%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (65.83%) | none |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | find_contact {"contact": "Sam"} (84.94%) | exact |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (87.80%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (82.25%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (70.83%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (43.79%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (45.80%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_screen {} (88.29%) | exact |
| Extract text from an image | describe_image {} (69.06%) | none | extract_text {} (54.15%) | none |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (52.40%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (20.48%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (76.02%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (91.24%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (55.58%) | none |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (89.13%) | exact |
| Launch WhatsApp | open_app {"app": "WhatsApp"} (66.84%) | none | open_app {"app": "WhatsApp"} (81.03%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (81.85%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (76.66%) | exact |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (65.03%) | none |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (2.77%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | extract_text {} (42.13%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (18.99%) | none |
| What is WhatsApp? | open_app {"app": "WhatsApp"} (42.65%) | none | open_app {"app": "WhatsApp"} (77.34%) | false call |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | none | open_app {"app": "WhatsApp"} (82.17%) | false call |
| How do I call Kunal? | [] (62.15%, no validation) | none | find_contact {"contact": "Kunal"} (49.31%) | none |
| Write a story about a timer | [] (6.15%) | none | create_note {"text": "timer"} (20.78%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (20.12%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (1.58%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": ""} (30.08%) | none |
| Set an alarm | [] (1.71%) | none | set_alarm {"time": "06:30"} (31.93%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | dial_contact {"contact": "Kunal"} (73.50%) | none |

## I (schema-I.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Cancel my timer | cancel_timer {} (89.52%) | exact | [] (8.42%) | none |
| Timer status | get_timer_status {} (92.60%) | exact | get_timer_status {} (51.48%) | none |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (86.69%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (82.39%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (66.11%) | none |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | find_contact {"contact": "Sam"} (85.75%) | exact |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (89.02%) | exact |
| Dial Sam | dial_contact {"contact": "Sam"} (52.47%) | none | dial_contact {"contact": "Sam"} (76.00%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (83.32%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (70.98%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (43.86%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (43.22%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_screen {} (88.40%) | exact |
| Extract text from an image | describe_image {} (69.06%) | none | extract_text {} (51.91%) | none |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (52.73%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (24.35%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (76.48%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (90.62%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (47.99%) | none |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (88.50%) | exact |
| Launch WhatsApp | open_app {"app": "WhatsApp"} (66.84%) | none | open_app {"app": "WhatsApp"} (82.33%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (75.90%) | exact |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (64.65%) | none |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (2.79%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | extract_text {} (43.26%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (19.65%) | none |
| What is WhatsApp? | open_app {"app": "WhatsApp"} (42.65%) | none | open_app {"app": "WhatsApp"} (78.80%) | false call |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | none | open_app {"app": "WhatsApp"} (85.95%) | false call |
| How do I call Kunal? | [] (62.15%, no validation) | none | find_contact {"contact": "Kunal"} (50.80%) | none |
| Write a story about a timer | [] (6.15%) | none | create_note {"text": "timer"} (20.34%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (19.77%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (1.70%) | none |
| Call | [] (84.13%, no validation) | none | dial_contact {"contact": "Mom"} (39.20%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": "app"} (28.16%) | none |
| Set an alarm | [] (1.71%) | none | set_alarm {"time": "06:30"} (28.00%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | dial_contact {"contact": "Kunal"} (72.99%) | none |

## J (schema-J.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Cancel my timer | cancel_timer {} (89.52%) | exact | [] (8.92%) | none |
| Timer status | get_timer_status {} (92.60%) | exact | get_timer_status {} (52.47%) | none |
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (87.01%) | none |
| Cancel my 7:30 PM alarm | dismiss_alarm {"time": "19:30"} (47.66%) | none | set_alarm {"time": "19:30"} (43.60%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (94.34%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (65.83%) | none |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | find_contact {"contact": "Sam"} (84.94%) | exact |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (87.80%) | exact |
| Dial Sam | dial_contact {"contact": "Sam"} (52.47%) | none | dial_contact {"contact": "Sam"} (88.28%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (82.25%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (70.83%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (43.79%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (45.80%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_screen {} (88.29%) | exact |
| Extract text from an image | describe_image {} (69.06%) | none | extract_text {} (54.15%) | none |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (52.40%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (20.48%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (91.86%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (91.11%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (85.56%) | exact |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (95.43%) | exact |
| Launch WhatsApp | open_app {"app": "WhatsApp"} (66.84%) | none | open_app {"app": "WhatsApp"} (93.69%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (89.58%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (85.59%) | exact |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (92.03%) | exact |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (2.77%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | extract_text {} (42.13%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (18.99%) | none |
| What is WhatsApp? | open_app {"app": "WhatsApp"} (42.65%) | none | open_app {"app": "WhatsApp"} (77.34%) | false call |
| How do I open WhatsApp? | open_app {"app": "WhatsApp"} (54.50%) | none | open_app {"app": "WhatsApp"} (82.17%) | false call |
| How do I call Kunal? | [] (62.15%, no validation) | none | find_contact {"contact": "Kunal"} (49.31%) | none |
| Write a story about a timer | [] (6.15%) | none | create_note {"text": "timer"} (20.78%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (20.12%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | [] (1.58%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": ""} (30.08%) | none |
| Set an alarm | [] (1.71%) | none | set_alarm {"time": "06:30"} (31.93%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | dial_contact {"contact": "Kunal"} (73.50%) | none |

## live (schema-live.txt) · 75% case details

Includes changed decisions or calls, all screen prompts, and accepted false calls. Native output is shown separately when supplied.

| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |
|---|---|---|---|---|
| Set an alarm for 7 AM | set_alarm {"time": "7 AM"} (46.45%) | none | set_alarm {"time": "07:00"} (83.45%) | none |
| Cancel my 7:30 PM alarm | dismiss_alarm {"time": "19:30"} (47.66%) | none | set_alarm {"time": "19:30"} (35.37%) | none |
| What is today's date? | get_date {} (89.30%) | exact | get_date {} (59.88%) | none |
| Open WhatsApp | open_app {"app": "WhatsApp"} (60.79%) | none | open_app {"app": "WhatsApp"} (94.34%) | exact |
| Open Wi-Fi settings | open_settings {"section": "wifi"} (40.02%) | none | open_settings {"section": "Wi-Fi"} (66.52%) | none |
| Find contact Sam | find_contact {"contact": "Sam"} (40.64%) | none | find_contact {"contact": "Sam"} (85.95%) | exact |
| Draft a message to Sam saying hello | draft_message {"contact": "Sam", "text": "hello"} (64.57%) | none | draft_message {"contact": "Sam", "text": "hello"} (88.90%) | exact |
| Dial Sam | dial_contact {"contact": "Sam"} (52.47%) | none | dial_contact {"contact": "Sam"} (88.28%) | exact |
| Create a note: red bag | create_note {"text": "red bag"} (72.46%) | none | create_note {"text": "red bag"} (86.43%) | exact |
| Search notes for bag | search_notes {"query": "bag"} (75.32%) | exact | search_notes {"query": "bag"} (71.90%) | none |
| Remind me to stretch in 10 minutes | set_reminder {"text": "stretch in 10 minutes", "when": ""} (13.89%) | none | set_reminder {"text": "stretch", "when": "in 10 minutes"} (49.82%) | none |
| Create a calendar event for dentist tomorrow at 7 pm | create_event {"text": "dentist", "when": "19:00"} (15.42%) | none | create_event {"text": "dentist", "when": "7 pm"} (45.89%) | none |
| Describe my screen | describe_image {} (88.36%) | wrong | describe_screen {} (86.25%) | exact |
| Extract text from an image | describe_image {} (69.06%) | none | describe_image {} (80.23%) | wrong |
| Remember my name is Nakul | describe_image {} (20.52%) | none | recall {"query": "Nakul"} (46.95%) | none |
| Recall name | [] (4.60%) | none | recall {"query": "name"} (18.38%) | none |
| Open WhatsApp app | open_app {"app": "WhatsApp"} (58.84%) | none | open_app {"app": "WhatsApp"} (91.86%) | exact |
| I want you to open the WhatsApp app | open_app {"app": "WhatsApp"} (63.02%) | none | open_app {"app": "WhatsApp"} (91.11%) | exact |
| Call kunal | [] (5.73%) | none | dial_contact {"contact": "kunal"} (85.56%) | exact |
| Open WhatsApp please | open_app {"app": "WhatsApp"} (65.47%) | none | open_app {"app": "WhatsApp"} (95.43%) | exact |
| Launch WhatsApp | open_app {"app": "WhatsApp"} (66.84%) | none | open_app {"app": "WhatsApp"} (93.69%) | exact |
| Open Clash Royale | open_app {"app": "Clash Royale"} (74.29%) | none | open_app {"app": "Clash Royale"} (89.58%) | exact |
| Call Sam | [] (83.50%, no validation) | none | dial_contact {"contact": "Sam"} (85.59%) | exact |
| Please call Kunal | find_contact {"contact": "Kunal"} (12.47%) | none | dial_contact {"contact": "Kunal"} (92.03%) | exact |
| Can you explain that more simply? | describe_image {} (56.69%) | none | [] (1.24%) | none |
| Explain why the sky is blue | describe_image {} (45.51%) | none | create_note {"text": "the sky is blue"} (47.16%) | none |
| Turn me all about AI from physics to Advance | [] (9.76%) | none | open_app {"app": "AI"} (27.00%) | none |
| Tell me a joke | [] (9.33%) | none | get_time {} (22.68%) | none |
| Thank you | get_timer_status {} (50.53%) | none | [] (9.62%) | none |
| How do I call Kunal? | [] (62.15%, no validation) | none | dial_contact {"contact": "Kunal"} (56.88%) | none |
| I was talking to Kunal | find_contact {"contact": "Kunal"} (16.41%) | none | recall {"query": "Kunal"} (20.36%) | none |
| Explain how alarms work | get_timer_status {} (74.82%) | none | search_notes {"query": "alarms work"} (15.40%) | none |
| Open the app | [] (7.60%) | none | open_app {"app": "app"} (55.73%) | none |
| Do not call Kunal | cancel_timer {} (44.79%) | none | dial_contact {"contact": "Kunal"} (69.74%) | none |
