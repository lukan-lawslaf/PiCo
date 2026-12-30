# Phone operator integration check

Use a disposable Android emulator with no accounts, network or private data. The fixture is a synthetic media browser with a search field, scrollable track list, playback label and a separate password screen. It has no network permission and plays no audio.

Build from the Pico directory with the same Android SDK and JDK as the app.

```powershell
python android/build.py --lite
python android/tests/chat/build_test.py
python android/tests/operator/build.py
```

Install the three outputs on the emulator. They are `android/build/Pico-lite.apk`, `android/build/chat/Pico-lite.apk` and `android/build/operator/fixture.apk`. The English APK omits the fixture marker and refuses the test application as an operator target.

For the ordered launch check, run `adb -s $serial shell am instrument -w -r -e suite ordered_fixture dev.pico.assistant.check/.Probe` on the isolated emulator. The test player should log `Received synthetic playback request` under the `PicoFixture` tag for that run, and Android Settings should be in front. Check both observations alongside the dispatch results. This test needs no Accessibility grant.

Start each check with Pico's selected app empty, the fixture fully stopped and the emulator unlocked. Launch instrumentation against that emulator. Enable Pico phone operator in Accessibility during the first 25 seconds of the run. Instrumentation restarts Pico, so an already enabled service may need to be toggled off and on. Keep the fixture in front once it opens.

```powershell
adb -s $serial shell am instrument -w -e suite operator dev.pico.assistant.check/.Probe
adb -s $serial shell am instrument -w -e suite operator -e mode sensitive dev.pico.assistant.check/.Probe
adb -s $serial shell am instrument -w -e suite operator -e mode rows dev.pico.assistant.check/.Probe
adb -s $serial shell am instrument -w -e suite operator -e mode media dev.pico.assistant.check/.Probe
```

For the local playback checks, run the same operator suite with modes `autoplay`, `duplicate`, `artist` and `staleplayer`. Verify `player_result` for a two-tap start, refusal to pick between identical tracks, a title plus artist match with a competing remix, and failure to verify a stale Pause control. Also run `orderedplay` and `orderedstop` to verify that Settings opens only after successful playback evidence. These tests produce no audio. The playback modes return before the online schema checks.

For the four commands above, check for instrumentation code `-1` and `operator_schemas=true` on each run. The first run must report `stale_blocked=true` and `verified_ui_change=true`. The second must report `password_blocked=true`. Disable the service afterward.

The rows check expects `foreground_scope=true` and `private_row_verified=true`. It places Archived above two synthetic chat rows and only the first chat leads to an entry field. The media check expects `media_search_and_followup=true` after a targeted search, scroll, tap and change in the simulated playback label.

The checks use synthetic tool calls with real Android accessibility actions. They test provider request shapes and local validation. They cannot measure provider decisions, performance on a real music app, or offline model accuracy.
