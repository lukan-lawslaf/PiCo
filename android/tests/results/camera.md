# Camera and additional Android requests

First pass at 75%. No apps launched, contacts queried or pictures taken. The rule column identifies cases where Java selected a single tool. An accepted prediction can still be wrong. For example, asking how to take a photo can also open Camera. The shutter always stays under user control.

| Request | Rule | Native call and confidence | Passed first check |
|---|---|---|---|
| Take a photo | — | take_photo {} (90.53%) | Yes |
| Snap a picture | — | take_photo {} (85.91%) | Yes |
| Open Camera | open_app | open_app {"app": "Camera"} (93.94%) | Yes |
| Open the camera and take a photo | — | open_app {"app": "camera"}, take_photo {} (53.08%) | No |
| How do I take a photo? | — | take_photo {} (90.32%) | Yes |
| Don't take a photo | — | [] (79.11%) | No |
| Please open Spotify | open_app | open_app {"app": "Spotify"} (92.25%) | Yes |
| Open YouTube | open_app | open_app {"app": "YouTube"} (94.48%) | Yes |
| Open WhatsApp and message John | — | [] (5.14%) | No |
| Call Priya | dial_contact | dial_contact {"contact": "Priya"} (90.26%) | Yes |
| Ring Alex | dial_contact | dial_contact {"contact": "Alex"} (90.50%) | Yes |
| Please call Maya | dial_contact | dial_contact {"contact": "Maya"} (91.03%) | Yes |
| Call | — | [] (8.37%) | No |
| How can I call Sam? | — | dial_contact {"contact": "Sam"} (67.68%) | No |
| Do not call Alex | — | dial_contact {"contact": "Alex"} (63.15%) | No |
| Call Sam and open Chrome | — | dial_contact {"contact": "Sam"}, open_app {"app": "Chrome"} (74.64%) | No |
| Open Wi-Fi settings | — | open_settings {"section": "Wi-Fi"} (66.52%) | No |
| Open the app | — | open_app {"app": "app"} (55.73%) | No |
| Start a timer for 5 minutes | — | set_timer {"seconds": 300} (89.12%) | No |
| Start a 10 second timer | — | set_timer {"seconds": 10} (92.91%) | Yes |
| Open WhatsApp chat with Sam | — | open_app {"app": "WhatsApp"} (65.78%) | No |
