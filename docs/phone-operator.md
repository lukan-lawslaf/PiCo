# Phone operator · Pico 0.23

Chat and Gemini Live can launch installed apps by name. With Android Accessibility connected, they can go Home, go Back, show recent apps and scroll a supported foreground view. These actions do not send screen labels to a provider. A launch check compares the foreground package with the requested app. Arbitrary taps across the phone are unavailable. WhatsApp positions and online access to a selected app have separate switches.

Ordinary app launches, playback, media transport and navigation skip extra Pico prompts. **Review every online chat step** and **Review Gemini Live actions** still take priority in their respective modes. Ambiguous app names may bring up a chooser. Android permissions and final send or dial controls still apply.

## Live after switching apps

The ongoing Live session can request Clock alarms, Settings screens, map searches, directions, browser searches, the Gmail important unread filter and Instagram Reels through Android when the operator is connected. A successful handoff only means Android accepted the request. Clock can require its own confirmation. Actions that need Pico’s permissions or pickers can wait for review through the notification for up to 45 seconds. A new accepted action replaces the waiting one. Locking, ending the session or muting cancels it.

Live uses Android media output. To request the built-in speaker, tap **Use phone speaker** or ask Live. The preference ends with the session. The button remains available with model tools disabled.

## Playback on the phone

Enable **Tools → Phone operator → Find the track and play**. Choose **Play on device** to enter a title directly, or use Chat or Live. The local playback path supports Spotify, YouTube Music, YouTube and VLC when installed. An explicit player takes priority over a selected default. The media app receives the query and may use data or update its history. The matching process keeps player labels local. Online chat prompts and any separately enabled screen sharing still use the selected provider.

Pico requests playback, checks the foreground player and looks for one visible match. It checks the target twice before tapping and can press a separate Play control. On YouTube, a paused video can hide that button. After selecting a match, Pico can reveal the video controls once, then press the identified Play button if it is still paused. **Stop** cancels pending steps. It does not undo a tap or pause audio that already started. The player’s Pause control and title provide visual evidence. For players that hide transport controls, Pico can also report when audio starts after selecting a matching result. This requires three consecutive active readings in the foreground player after silence. Android’s audio activity indicator cannot identify which track is audible, so the result leaves the title unconfirmed. An audio ad can also trigger that indication. Login prompts, ads, duplicate results, hidden controls, localization and account restrictions can prevent selection or verification.

## Following a request across apps

For Chat and Live, enable **Device actions** in Settings and **Allow tool proposals** in the online provider settings. Start a fresh Live session after changing settings. Live shows whether actions are enabled. Sharing your screen does not enable or disable app launches. With the operator connected, a running Live session can request a new app even after leaving Pico. Android can still block background launches.

For “Play a track in YouTube Music and then open WhatsApp”, Pico resolves both apps first. With local playback enabled in a supported player, the second launch waits for playback evidence. If the check fails, Pico skips that launch. With ordinary Android handoff only, Pico dispatches the launches in order and reports playback as unverified. Opening WhatsApp does not require chat-position access.

During Live, ask Pico to open WhatsApp, then ask it to open the first visible chat. With **Tools → Phone operator → WhatsApp → Open chats by position** enabled, Pico can verify the foreground app and use the chat list while Pico is in the background. The first row means the top visible conversation, excluding Archived and filters. The operator checks the row twice, taps once and checks for a conversation screen. Opening a conversation can mark messages read. The operator reads no names or chat text and cannot send anything. Sharing your screen separately can show Google the conversation.

With local playback off, a single music request can target the selected online player, return search results and let the model request a follow-up tap. An explicit player name takes precedence. Instagram Reels opens with an app-specific link. A launch request alone cannot establish playback.

## Setup

1. Open **Tools → Phone operator** and select an installed app. The initial list covers Spotify, YouTube Music, YouTube, VLC and Wikipedia. Support depends on the labels and actions exposed by each version of an app.
2. Read the disclosure and enable **Pico phone operator** under Android Accessibility. Return to Pico. Accessibility grants broad device access, so only install a build you trust. Android and device policy can restrict this setting.
3. For local use, enter an optional goal and search term, then choose **Open with offline controls**. The local language model can highlight a suggestion. The user selects the actual action. A local task makes no calls to a model provider.
4. To enable online operation, turn on **Use in chat and Gemini Live** for the selected app. Select an online model with tool calling, enable device actions and start a fresh conversation or Live session. Ask for a specific task inside that app. Changing the selected app resets the online setting.
5. Tap **Stop** in the floating bar to cancel. Tap the app name to move the bar. To revoke access, disconnect the selected app and turn off the service from the operator panel.

With online access enabled, visible labels from the selected app may go to the chat provider or Google. They can contain personal information. The raw control list stays out of Pico's saved conversation history. Answers can still include details from those labels. Gemini camera and screen sharing have separate consent and separate data flows.

## Execution

The model chooses between existing Android actions and the operator functions. Opening a music app through a normal Android intent remains a handoff. A request to play media alone does not prove the player started.

| Function | Behavior |
| --- | --- |
| `set_live_output` | Requests speaker or automatic media output for this Live session only. |
| `search_browser` | Opens an encoded Google query in Chrome or the default browser. The search provider receives the requested terms. |
| `review_gmail` | Opens the important unread filter in Gmail’s web interface. Message contents stay in Gmail. |
| `open_whatsapp_chat` | Looks up a contact locally. Optional message text is passed as a reviewed draft. The user sends it. |
| `navigate_phone` | Requests Home, Back, Recents or a vertical scroll. The result reports whether Android accepted the action. |
| `inspect_app` | Opens the selected app on the first call. Returns short visible labels and temporary IDs. Later calls refresh the list. |
| `tap_control` | Reacquires a visible clickable node, compares its identity, label and bounds, and requests the Android click action. |
| `scroll_controls` | Scrolls one identified container forward or backward. |
| `fill_search` | Fills a search field with up to 120 characters. Submission requires a separate available control. |
| `open_whatsapp_row` | Opens one visible position from 1 to 20 in the standard WhatsApp app. No names, message previews or control labels go to the model. Ends navigation for this turn. |
| `open_instagram_reels` | Requests the Reels viewer in the installed Instagram app. No general access to Instagram controls. |

Each result distinguishes a new observation, stale target, rejected action, unchanged screen or visible change. A changed screen is evidence for the model to inspect. It cannot prove a purchase, delivery or playback. A model can skip tools, target the wrong item or misinterpret a screen. Controls rendered without accessible labels may be unavailable. If YouTube declines a control click, the service can tap inside its video overlay once to reveal playback controls. The service reacquires that overlay and verifies the package, window, bounds and label first. Models cannot supply coordinates. No shell commands, general text entry, device-wide screen history or background planner are included.

Only one screen operation can be pending. Online tasks have a six-call turn budget. The operator expires after two minutes. Ordinary chat reviews and Live reviews remain separate. The offline catalog, Needle predictions, original and reversed checks, confidence thresholds and rewrite path are unchanged.

## Design sources

These are design references. No third-party agent runtime is bundled.

- [Artemis fork at the reviewed revision](https://github.com/lukan-lawslaf/artemis/tree/351ca8422f7b5b54e80a9c1ce03a222e02415b6b) — [Flash](https://github.com/lukan-lawslaf/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/flash/runner.py) observes a screen, selects an action and records another observation. Pro separates planning, perception, operation, validation, summaries and checkpoint checks. The toolkit also includes visual targeting, OCR, an Android helper, ADB drivers, traces, replay and an MCP server. Pico uses fresh target IDs, one operation at a time and result checks. The host stack, planner, OCR fusion, shell and recording are outside this mobile implementation.
- [PicoClaw registry](https://github.com/sipeed/picoclaw/blob/main/pkg/tools/registry.go) — a shared schema supplies the chat and Live tool descriptions and validation.
- [Pi agent loop](https://github.com/earendil-works/pi/blob/main/packages/agent/src/agent-loop.ts) — keep Android outcomes independent of provider messages. Each provider adapter preserves its own call IDs.
- [Xibe tool policy](https://github.com/xibe-ai/xibe/blob/master/include/xibe/tool/policy.hpp) — separate action selection, permission checks, approval, cancellation and execution.
- [Gray events](https://github.com/vstaln/gray/blob/main/crates/gray-core/src/event.rs) — distinguish work requested from effects observed. Preserve earlier results after a later interruption.

## What to reuse next

| Source capability | How it works | Pico decision |
| --- | --- | --- |
| [Artemis observation](https://github.com/lukan-lawslaf/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/mcp/observation.py) | Joins screenshots, UI hierarchy and optional OCR, with separate error states. | Start with the hierarchy. Investigate visual assistance for unlabeled controls only during explicit screen sharing. |
| [Artemis targeting](https://github.com/lukan-lawslaf/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/explorer/tiers.py) | Combines indexed elements with different amounts of visual exploration. | Require a fresh ID for every tap. A stale ID returns a fresh observation without tapping. |
| [Artemis Pro validation](https://github.com/lukan-lawslaf/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/validator/execution_loop.py) | Can recheck targets for single actions. Bursts skip the full checks. | Reject screen bursts. Reacquire the active window, check identity and bounds and observe the next screen. |
| [Artemis planning](https://github.com/lukan-lawslaf/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/planner/planner.py) | Maintains milestones and verification checkpoints for long tasks. | Keep six online calls per turn. Consider a user-visible goal and checkpoint list after collecting real-device completion and latency data. |
| [Artemis history](https://github.com/lukan-lawslaf/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/memory/transcript.py) | Records execution stages and observations for diagnosis and replay. | Persist visible replies only. Do not replay pending taps after interruption or restart. |
| [Artemis desktop tools](https://github.com/lukan-lawslaf/artemis#quick-start) | Python host, ADB, scrcpy, recording, interactive interface and MCP integration for coding assistants. | Useful for QA. The mobile implementation does not run a remote-control server or install global IDE rules. |
| [PicoClaw tool loop](https://github.com/sipeed/picoclaw/blob/main/pkg/tools/toolloop.go) and [Pi sessions](https://github.com/earendil-works/pi/blob/main/packages/coding-agent/src/core/session-manager.ts) | Separate tools from inference, retain message provenance and bound work. | Keep Android callbacks local to the current turn. A later iteration could add redacted per-step receipts to Pico’s chat library. |
| [Gray compaction](https://github.com/vstaln/gray/blob/main/crates/gray-core/src/agent_compact.rs) and [Xibe lifecycle](https://github.com/xibe-ai/xibe/blob/master/include/xibe/domain/session.hpp) | Bound context, isolate cancellation and distinguish session phases. | Keep short control lists and current-session state. Avoid another summarization model on the phone. |

The [device checks](../android/tests/results/README.md) separate the Android request, result selection, the displayed player state and Android audio activity. No microphone recording is required.

## Distribution

This is a development feature for personal testing. [Google Play's Accessibility API policy](https://support.google.com/googleplay/android-developer/answer/10964491) restricts autonomous actions by general assistants. Do not submit the autonomous accessibility implementation as a general-purpose Play build. A store build needs a separate policy review and an appropriate feature set.
