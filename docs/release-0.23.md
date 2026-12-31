## Pico 0.23 for Android

[Download Pico-English.apk](https://github.com/lukan-lawslaf/PiCo/releases/download/v0.23/Pico-English.apk) · 301.2 MB · Android 8 or later · ARM64 with FP16 and dot product support

This development-signed build includes the English on-device models. It upgrades 0.22 in place when the signing key matches. Online providers require your own accounts and may charge for use.

### Live across apps

- With the phone operator connected, open Spotify and then ask Live to show your alarms or set one for noon. Pico can request Clock, Settings, maps and browser searches without first returning to its own screen. Android may decline a launch, and Clock may require confirmation. A request alone cannot prove an alarm was saved.
- A request requiring Pico’s own interface can wait for review through the Live notification for 45 seconds. You can skip it or start another action. The existing review switches still apply.
- Voice follows Android media output. Use **Use phone speaker** in Live or ask to switch to speaker. **Use automatic audio output** restores the default route. The preference affects this session only.
- Repeated model responses no longer reset the action guard on their own. A new user transcript after a response allows another request.

### Chat and shared text

- Online Chat and Live can search for a topic in Chrome and prepare a WhatsApp message for a named contact. The browser receives the query. Verify the recipient and press Send in WhatsApp yourself.
- **Settings → Gmail & shared text** opens Gmail’s important unread search or summarizes a passage you provide. You can also select or share plain text with **Review with Pico**. Summaries run locally, outside chat history and phone controls. Pico has no direct mailbox access.
- A busy provider can trigger one bounded retry of an image or PDF upload after HTTP 503. Failed uploads stay in the open draft. A retry cannot guarantee provider availability.
- Offline chat uses a text-only response when an action rewrite fails validation. It can restore up to three recent local exchanges when reopening a chat. The local model can still miss context or give an incomplete answer.

### Verification

[Device and emulator checks](https://github.com/lukan-lawslaf/PiCo/blob/v0.23/android/tests/results/README.md) · [Phone operator and privacy](https://github.com/lukan-lawslaf/PiCo/blob/v0.23/docs/phone-operator.md) · [Model details](https://github.com/lukan-lawslaf/PiCo/tree/v0.23/training/final)

SHA-256 for `Pico-English.apk` (301,184,140 bytes)

```text
bbb54b9ec233bf72d511a913dc3cd56072e818b1e293df51600ff3a7937bb4e2
```
