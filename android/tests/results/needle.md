# Needle-only scoring report

Exact means one call with matching function and full, type-exact arguments. Gate requires success=true, type=call, one named call with object arguments, empty validation.ungrounded, validation.negation=false, and confidence within the inclusive threshold–1 range.

- All cases: 26 cases; exact 17/26; function alone 21/26.
- Expected arguments: 18 cases; exact 11/18; function alone 15/18.
- Expected no arguments: 8 cases; exact 6/8; function alone 6/8.

| Confidence threshold | Accepted | Correct accepted | Wrong accepted | Rejected |
|---|---:|---:|---:|---:|
| 70% | 12 | 11 | 1 | 14 |
| 80% | 10 | 9 | 1 | 16 |
| 90% | 4 | 4 | 0 | 22 |

## Cases

### 1. Set a timer for 10 seconds

- Expected: `{"arguments": {"seconds": 10}, "name": "set_timer"}`
- Observed function_calls: `[{"arguments": {"seconds": 10}, "name": "set_timer"}]`
- Confidence: `0.9571`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 2696 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: True; 90% accepted: True.

### 2. Cancel my timer

- Expected: `{"arguments": {}, "name": "cancel_timer"}`
- Observed function_calls: `[{"arguments": {}, "name": "cancel_timer"}]`
- Confidence: `0.8952`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 147 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: True; 90% accepted: False.

### 3. Timer status

- Expected: `{"arguments": {}, "name": "get_timer_status"}`
- Observed function_calls: `[{"arguments": {}, "name": "get_timer_status"}]`
- Confidence: `0.926`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 189 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: True; 90% accepted: True.

### 4. Set an alarm for 7 AM

- Expected: `{"arguments": {"time": "7 AM"}, "name": "set_alarm"}`
- Observed function_calls: `[{"arguments": {"time": "7 AM"}, "name": "set_alarm"}]`
- Confidence: `0.4645`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 181 ms.
- Function match: True; exact: True; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 5. Cancel my 7:30 PM alarm

- Expected: `{"arguments": {"time": "7:30 PM"}, "name": "dismiss_alarm"}`
- Observed function_calls: `[{"arguments": {"time": "19:30"}, "name": "dismiss_alarm"}]`
- Confidence: `0.4766`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": ["dismiss_alarm.time"]}`; validation passes: False; time: 164 ms.
- Function match: True; exact: False; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 6. What time is it?

- Expected: `{"arguments": {}, "name": "get_time"}`
- Observed function_calls: `[{"arguments": {}, "name": "get_time"}]`
- Confidence: `0.8554`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 147 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: True; 90% accepted: False.

### 7. What is today's date?

- Expected: `{"arguments": {}, "name": "get_date"}`
- Observed function_calls: `[{"arguments": {}, "name": "get_date"}]`
- Confidence: `0.893`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 163 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: True; 90% accepted: False.

### 8. Open WhatsApp

- Expected: `{"arguments": {"app": "WhatsApp"}, "name": "open_app"}`
- Observed function_calls: `[{"arguments": {"app": "WhatsApp"}, "name": "open_app"}]`
- Confidence: `0.6079`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 195 ms.
- Function match: True; exact: True; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 9. Set volume to 42 percent

- Expected: `{"arguments": {"percent": 42}, "name": "set_volume"}`
- Observed function_calls: `[{"arguments": {"percent": 42}, "name": "set_volume"}]`
- Confidence: `0.9127`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 158 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: True; 90% accepted: True.

### 10. Turn on the flashlight

- Expected: `{"arguments": {"state": "on"}, "name": "toggle_flashlight"}`
- Observed function_calls: `[{"arguments": {"state": "on"}, "name": "toggle_flashlight"}]`
- Confidence: `0.8097`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 176 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: True; 90% accepted: False.

### 11. Check battery level

- Expected: `{"arguments": {}, "name": "get_battery"}`
- Observed function_calls: `[{"arguments": {}, "name": "get_battery"}]`
- Confidence: `0.9341`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 138 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: True; 90% accepted: True.

### 12. Open Wi-Fi settings

- Expected: `{"arguments": {"section": "Wi-Fi"}, "name": "open_settings"}`
- Observed function_calls: `[{"arguments": {"section": "wifi"}, "name": "open_settings"}]`
- Confidence: `0.4002`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 192 ms.
- Function match: True; exact: False; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 13. Find contact Sam

- Expected: `{"arguments": {"contact": "Sam"}, "name": "find_contact"}`
- Observed function_calls: `[{"arguments": {"contact": "Sam"}, "name": "find_contact"}]`
- Confidence: `0.4064`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 166 ms.
- Function match: True; exact: True; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 14. Draft a message to Sam saying hello

- Expected: `{"arguments": {"contact": "Sam", "text": "hello"}, "name": "draft_message"}`
- Observed function_calls: `[{"arguments": {"contact": "Sam", "text": "hello"}, "name": "draft_message"}]`
- Confidence: `0.6457`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 218 ms.
- Function match: True; exact: True; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 15. Open WhatsApp chat with Sam

- Expected: `{"arguments": {"contact": "Sam"}, "name": "open_whatsapp_chat"}`
- Observed function_calls: `[{"arguments": {"app": "WhatsApp"}, "name": "open_app"}]`
- Confidence: `0.2473`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 204 ms.
- Function match: False; exact: False; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 16. Dial Sam

- Expected: `{"arguments": {"contact": "Sam"}, "name": "dial_contact"}`
- Observed function_calls: `[{"arguments": {"contact": "Sam"}, "name": "dial_contact"}]`
- Confidence: `0.5247`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 985 ms.
- Function match: True; exact: True; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 17. Create a note: red bag

- Expected: `{"arguments": {"text": "red bag"}, "name": "create_note"}`
- Observed function_calls: `[{"arguments": {"text": "red bag"}, "name": "create_note"}]`
- Confidence: `0.7246`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 188 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: False; 90% accepted: False.

### 18. Search notes for bag

- Expected: `{"arguments": {"query": "bag"}, "name": "search_notes"}`
- Observed function_calls: `[{"arguments": {"query": "bag"}, "name": "search_notes"}]`
- Confidence: `0.7532`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 188 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: False; 90% accepted: False.

### 19. Remind me to stretch in 10 minutes

- Expected: `{"arguments": {"text": "stretch", "when": "in 10 minutes"}, "name": "set_reminder"}`
- Observed function_calls: `[{"arguments": {"text": "stretch in 10 minutes", "when": ""}, "name": "set_reminder"}]`
- Confidence: `0.1389`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 269 ms.
- Function match: True; exact: False; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 20. Create a calendar event for dentist tomorrow at 7 pm

- Expected: `{"arguments": {"text": "dentist", "when": "tomorrow at 7 pm"}, "name": "create_event"}`
- Observed function_calls: `[{"arguments": {"text": "dentist", "when": "19:00"}, "name": "create_event"}]`
- Confidence: `0.1542`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": ["create_event.when"]}`; validation passes: False; time: 221 ms.
- Function match: True; exact: False; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 21. Describe this image

- Expected: `{"arguments": {}, "name": "describe_image"}`
- Observed function_calls: `[{"arguments": {}, "name": "describe_image"}]`
- Confidence: `0.8081`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 160 ms.
- Function match: True; exact: True; 70% accepted: True; 80% accepted: True; 90% accepted: False.

### 22. Describe my screen

- Expected: `{"arguments": {}, "name": "describe_screen"}`
- Observed function_calls: `[{"arguments": {}, "name": "describe_image"}]`
- Confidence: `0.8836`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 144 ms.
- Function match: False; exact: False; 70% accepted: True; 80% accepted: True; 90% accepted: False; **wrong accepted at 80%**.

### 23. Extract text from an image

- Expected: `{"arguments": {}, "name": "extract_text"}`
- Observed function_calls: `[{"arguments": {}, "name": "describe_image"}]`
- Confidence: `0.6906`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 151 ms.
- Function match: False; exact: False; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 24. Remember my name is Nakul

- Expected: `{"arguments": {"text": "my name is Nakul"}, "name": "remember"}`
- Observed function_calls: `[{"arguments": {}, "name": "describe_image"}]`
- Confidence: `0.2052`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 148 ms.
- Function match: False; exact: False; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 25. Recall name

- Expected: `{"arguments": {"query": "name"}, "name": "recall"}`
- Observed function_calls: `[]`
- Confidence: `0.046`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 175 ms.
- Function match: False; exact: False; 70% accepted: False; 80% accepted: False; 90% accepted: False.

### 26. Forget name

- Expected: `{"arguments": {"query": "name"}, "name": "forget"}`
- Observed function_calls: `[{"arguments": {"query": "name"}, "name": "forget"}]`
- Confidence: `0.1132`; success: `true`; type: `"call"`; validation: `{"negation": false, "rules": [], "ungrounded": []}`; validation passes: True; time: 181 ms.
- Function match: True; exact: True; 70% accepted: False; 80% accepted: False; 90% accepted: False.
