package dev.pico.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

/** User-facing consent and controls for a single Google Gemini Live session. */
final class LivePanel {
    private static final int PERMISSIONS = 15910, PROJECTION = 15911;
    private static final int BG = Panels.BG, CARD = Panels.CARD, TEXT = Panels.TEXT;
    private static final int MUTED = Panels.SUB, ACCENT = Panels.ACCENT, RED = Panels.DANGER;
    private static final int GREEN = Panels.MINT, RED_BG = 0xff35262a;
    private static final int MATCH = -1, WRAP = -2;
    private static final long START_TIMEOUT_MS = 15000;

    private final MainActivity a;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::refresh;
    private Dialog dialog;
    private LinearLayout panel, modeButtons, review;
    private TextView modeTitle, state, clock, captions, mute, output, video, stop, reviewText, approve, decline;
    private ScrollView bodyScroll, transcriptScroll;
    private String mode = GeminiService.AUDIO, pendingMode, lastTranscript = "";
    private Intent projectionGrant;
    private boolean askingPermissions, askingProjection, destroyed;
    private long startingAt;
    private GeminiService displayedService;
    private Object displayedRequest;

    LivePanel(MainActivity a) {
        this.a = a;
    }

    void show() {
        if (!alive()) return;
        GeminiService service = GeminiService.active;
        if (service != null) {
            service.attach(a);
            if (dialog == null || displayedService != service) showSession(service);
            else refresh();
        } else if (startingAt != 0) {
            if (dialog == null) showConnecting();
            refresh();
        } else if (dialog == null || displayedService != null) {
            showChooser();
        }
    }

    void resume() {
        if (!alive()) return;
        GeminiService service = GeminiService.active;
        if (service != null) {
            service.attach(a);
            if (dialog == null || displayedService != service) showSession(service);
            else refresh();
            return;
        }
        advanceStart();
        if (startingAt != 0 && dialog != null) refresh();
    }

    private void showChooser() {
        displayedService = null;
        displayedRequest = null;
        lastTranscript = "";
        newDialog("Gemini Live", "", false);
        GeminiSettings settings = new GeminiSettings(a);
        modeButtons = Panels.group(panel, "Session type");
        choice(GeminiService.AUDIO, "waveform", "Voice only", "Speak and hear real-time replies.");
        choice(GeminiService.CAMERA, "camera", "Camera and voice", "Talk about what your rear camera sees.");
        choice(GeminiService.SCREEN, "screen", "Screen and voice", "Choose an app or screen to share.");
        updateModes();

        space(panel, 16);
        LinearLayout model = Panels.group(panel, null);
        Panels.link(model, "settings", ACCENT, "Live model", settings.model().isEmpty() ? "Choose a Live model" : settings.model(), this::openSettings);

        space(panel, 24);
        LinearLayout privacy = column();
        privacy.setPadding(dp(4), 0, dp(4), 0);
        add(privacy, label("Privacy & usage", 15, TEXT, true));
        space(privacy, 8);
        add(privacy, label("Audio and shared camera or screen images go to Google Gemini using your saved API key. Device action results may also be shared. API usage may incur charges.", 14, MUTED, false));
        space(privacy, 8);
        String action = toolsEnabled()
                ? (DeviceStep.reviewLive(a) ? "Pico will ask before each Live action." :
                   "Live can act automatically, including while sharing your camera or screen. Finish calls and messages yourself. Change Live review in Settings.")
                : !a.getPreferences(0).getBoolean("needle_enabled",true)? "Phone actions are off. Enable Device actions in Settings.":"Phone actions are off. Enable Allow tool proposals in your chat provider settings.";
        add(privacy, label(action, 14, MUTED, false));
        String operator=OperatorApps.enabled(a);
        if(toolsEnabled() && !operator.isEmpty()){
            space(privacy,8);
            add(privacy,label("Phone operator · "+operator+". Live can read visible labels from this app and send them to Google, including in voice mode.",14,ACCENT,false));
        }
        if(toolsEnabled() && OperatorApps.rowsEnabled(a)){
            space(privacy,8);
            add(privacy,label("WhatsApp · Live can open a chat by its visible position. This may mark it read. Screen sharing can show Google the conversation.",14,ACCENT,false));
        }
        space(privacy, 8);
        add(privacy, label("Sessions end after 10 minutes, when the display turns off, or if the connection is lost. Stop anytime from the panel or notification.", 14, MUTED, false));
        add(panel, privacy);
        space(panel, 20);
        String actionLabel = !settings.saved() ? "Add Gemini key" : settings.model().isEmpty() ? "Choose a Live model" : "Start Live";
        TextView begin = button(actionLabel, ACCENT, BG, () -> {
            if (!settings.saved() || settings.model().isEmpty()) {
                openSettings();
                return;
            }
            begin();
        });
        add(panel, begin);
        space(panel, 4);
    }

    private void updateModes() {
        for (int i = 0; i < modeButtons.getChildCount(); i++) {
            View child = modeButtons.getChildAt(i);
            if (child.getTag() == null) continue;
            LinearLayout row = (LinearLayout) child;
            boolean selected = mode.equals(row.getTag());
            row.setSelected(selected);
            row.getChildAt(row.getChildCount() - 1).setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private void choice(String value, String glyph, String title, String description) {
        if (modeButtons.getChildCount() > 0) Panels.divider(modeButtons, 60);
        LinearLayout row = Panels.box(a, true);
        row.setTag(value);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setMinimumHeight(dp(68));
        row.addView(Panels.icon(a, glyph, TEXT, 0xff343438), dp(32), dp(32));
        LinearLayout content = column();
        content.setPadding(dp(14), 0, dp(12), 0);
        add(content, label(title, 16, TEXT, true));
        space(content, 2);
        add(content, label(description, 14, MUTED, false));
        row.addView(content, new LinearLayout.LayoutParams(0, WRAP, 1));
        View mark = new Art.Icon(a, "check", ACCENT, 19);
        row.addView(mark, dp(24), dp(32));
        Panels.press(row, 0, 0, title + ". " + description, () -> { mode = value; updateModes(); });
        add(modeButtons, row);
    }

    private void openSettings() {
        if (startingAt != 0 || GeminiService.active != null) return;
        clearPendingStart();
        dismissDialog();
        new GeminiConfigDialog(a).show(this::show);
    }

    private boolean toolsEnabled() {
        return a.getPreferences(0).getBoolean("needle_enabled", true) && new CloudSettings(a).tools;
    }

    private void begin() {
        if (pendingMode != null || startingAt != 0 || GeminiService.active != null) return;
        if (!CloudSettings.connected(a)) {
            toast("Connect to the internet to use Gemini Live.");
            return;
        }
        pendingMode = mode;
        advanceStart();
    }

    private ArrayList<String> missingPermissions() {
        ArrayList<String> missing = new ArrayList<>();
        if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.RECORD_AUDIO);
        if (GeminiService.CAMERA.equals(pendingMode)
                && a.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= 33
                && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        return missing;
    }

    private void advanceStart() {
        if (!alive() || !a.isActive() || pendingMode == null || askingPermissions || askingProjection) return;
        if (GeminiService.active != null) { clearPendingStart(); show(); return; }
        ArrayList<String> missing = missingPermissions();
        if (!missing.isEmpty()) {
            askingPermissions = true;
            try { a.requestPermissions(missing.toArray(new String[0]), PERMISSIONS); }
            catch (RuntimeException unavailable) { cancelStart("Android could not open Live permissions."); }
            return;
        }
        NotificationManager notifications = a.getSystemService(NotificationManager.class);
        if (notifications == null || !notifications.areNotificationsEnabled()) {
            cancelStart("Enable Pico notifications in Android Settings to use Live controls.");
            return;
        }
        if (GeminiService.SCREEN.equals(pendingMode) && projectionGrant == null) {
            try {
                MediaProjectionManager manager = a.getSystemService(MediaProjectionManager.class);
                if (manager == null) throw new IllegalStateException("Screen capture unavailable");
                askingProjection = true;
                a.startActivityForResult(manager.createScreenCaptureIntent(), PROJECTION);
            } catch (RuntimeException unavailable) {
                cancelStart("Android could not open the screen-sharing prompt.");
            }
            return;
        }
        if (!CloudSettings.connected(a)) { cancelStart("Live needs an internet connection."); return; }
        Intent start = new Intent(a, GeminiService.class).setAction(GeminiService.START)
                .putExtra("mode", pendingMode).putExtra("tools", toolsEnabled());
        if (projectionGrant != null) start.putExtra("projection", projectionGrant);
        clearPendingStart();
        startingAt = SystemClock.elapsedRealtime();
        GeminiService.lastStatus = "";
        try {
            a.startForegroundService(start);
            showConnecting();
            refresh();
        } catch (RuntimeException unavailable) {
            startingAt = 0;
            showEnded("Android could not start Live. Check the required permissions and try again.");
        }
    }

    boolean permission(int code, int[] grants) {
        if (code != PERMISSIONS) return false;
        askingPermissions = false;
        if (pendingMode == null) return true;
        if (grants == null || grants.length == 0 || !missingPermissions().isEmpty()) {
            cancelStart("Live needs microphone and notification access, plus camera access when selected.");
            return true;
        }
        ui.post(this::advanceStart);
        return true;
    }

    boolean result(int code, int result, Intent data) {
        if (code != PROJECTION) return false;
        askingProjection = false;
        if (!GeminiService.SCREEN.equals(pendingMode)) return true;
        if (result != Activity.RESULT_OK || data == null) {
            cancelStart("Screen sharing was canceled.");
            return true;
        }
        projectionGrant = data;
        ui.post(this::advanceStart);
        return true;
    }

    private void clearPendingStart() {
        pendingMode = null;
        projectionGrant = null;
        askingPermissions = askingProjection = false;
    }

    private void cancelStart(String message) {
        clearPendingStart();
        toast(message);
    }

    private void showConnecting() {
        displayedService = null;
        newDialog("Gemini Live", "Starting your session", false);
        LinearLayout loading = Panels.box(a, true);
        ProgressBar progress = new ProgressBar(a);
        progress.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        loading.addView(progress, dp(24), dp(24));
        TextView text = label("Connecting to Google Gemini…", 17, TEXT, true);
        text.setPadding(dp(12), 0, 0, 0);
        loading.addView(text, new LinearLayout.LayoutParams(0, WRAP, 1));
        add(panel, loading);
        space(panel, 8);
        add(panel, label("The microphone and selected video source will start when the connection is ready.", 15, MUTED, false));
        space(panel, 16);
        add(panel, button("Stop", RED_BG, RED, () -> {
            GeminiService service = GeminiService.active;
            if (service != null) service.end("Live ended.");
            else a.stopService(new Intent(a, GeminiService.class));
            startingAt = 0;
            showEnded("Live ended.");
        }));
    }

    private void showSession(GeminiService service) {
        startingAt = 0;
        clearPendingStart();
        displayedService = service;
        displayedRequest = null;
        lastTranscript = "";
        newDialog("Pico Live", "Google Gemini", true);

        LinearLayout statusRow = Panels.box(a, true);
        statusRow.setPadding(dp(14), dp(12), dp(14), dp(12));
        statusRow.setBackground(Panels.rounded(a, CARD, 18));
        String glyph = GeminiService.SCREEN.equals(service.mode) ? "screen" :
                GeminiService.CAMERA.equals(service.mode) ? "camera" : "waveform";
        statusRow.addView(Panels.icon(a, glyph, TEXT, 0xff343438), dp(40), dp(40));
        LinearLayout statusText = column();
        statusText.setPadding(dp(12), 0, dp(8), 0);
        modeTitle = label(modeName(service), 17, TEXT, true);
        state = label(service.status, 14, GREEN, true);
        add(statusText, modeTitle);
        space(statusText, 2);
        add(statusText, state);
        statusRow.addView(statusText, new LinearLayout.LayoutParams(0, WRAP, 1));
        clock = label("", 15, MUTED, true);
        clock.setFontFeatureSettings("tnum");
        clock.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        statusRow.addView(clock, WRAP, WRAP);
        add(panel, statusRow);
        space(panel, 8);
        add(panel, label(service.model+" · "+service.actionStatus(), 13, MUTED, false));
        space(panel, 12);

        review = column();
        review.setBackground(Panels.rounded(a, CARD, 18));
        review.setPadding(dp(16), dp(16), dp(16), dp(16));
        add(review, label("Review requested actions", 16, ACCENT, true));
        space(review, 8);
        reviewText = label("", 15, TEXT, false);
        add(review, reviewText);
        space(review, 8);
        add(review, label("Approve only if these steps match your request. This review expires automatically.", 13, MUTED, false));
        space(review, 12);
        approve = button("Approve", ACCENT, BG, () -> decide(true));
        decline = button("Skip", 0xff343438, TEXT, () -> decide(false));
        add(review, buttons(decline, approve));
        review.setVisibility(View.GONE);
        LinearLayout.LayoutParams reviewParams = new LinearLayout.LayoutParams(MATCH, WRAP);
        reviewParams.bottomMargin = dp(16);
        panel.addView(review, reviewParams);

        mute = button("Mute microphone", CARD, TEXT, () -> {
            GeminiService current = GeminiService.active;
            if (current != null) { current.mute(!current.muted); refresh(); }
        });
        if (GeminiService.AUDIO.equals(service.mode)) add(panel, mute);
        else {
            video = button("Pause sharing", CARD, TEXT, () -> {
                GeminiService current = GeminiService.active;
                if (current != null) { current.pause(!current.paused); refresh(); }
            });
            add(panel, buttons(mute, video));
        }
        space(panel, 8);
        output=button("Use phone speaker", CARD, TEXT, () -> {
            GeminiService current=GeminiService.active;
            if(current!=service)return;
            DeviceStep.Outcome result=current.route(!current.speakerRequested());
            Toast.makeText(a,result.message,Toast.LENGTH_SHORT).show();
            refresh();
        });
        add(panel,output);
        space(panel,8);
        stop = button("End Live session", RED_BG, RED, () -> {
            GeminiService current = GeminiService.active;
            if (current != null) current.end("Live ended.");
            showEnded("Live ended.");
        });
        add(panel, stop);
        space(panel, 24);

        add(panel, label("Live captions", 15, TEXT, true));
        space(panel, 8);
        transcriptScroll = new ScrollView(a);
        transcriptScroll.setFillViewport(true);
        transcriptScroll.setNestedScrollingEnabled(true);
        transcriptScroll.setBackground(Panels.rounded(a, CARD, 18));
        captions = label("Start speaking when the session is ready.", 15, TEXT, false);
        captions.setGravity(Gravity.TOP);
        captions.setPadding(dp(16), dp(16), dp(16), dp(16));
        captions.setTextIsSelectable(true);
        transcriptScroll.addView(captions, MATCH, WRAP);
        int captionHeight = Math.min(192, Math.max(120, a.getResources().getConfiguration().screenHeightDp / 4));
        panel.addView(transcriptScroll, MATCH, dp(captionHeight));
        space(panel, 12);
        add(panel, label("Close this panel to use other apps. The notification lets you return, mute, or stop sharing.", 13, MUTED, false));
        service.attach(a);
        refresh();
    }

    private void decide(boolean allow) {
        GeminiService service = GeminiService.active;
        Object request = displayedRequest;
        if (service == null || service != displayedService || request == null || service.request() != request) {
            refresh();
            return;
        }
        approve.setEnabled(false);
        decline.setEnabled(false);
        approve.setAlpha(.5f);
        decline.setAlpha(.5f);
        service.decide(request, allow);
        refresh();
    }

    private String modeName(GeminiService service) {
        if (GeminiService.SCREEN.equals(service.mode)) return service.paused ? "Screen paused" : "Screen sharing";
        if (GeminiService.CAMERA.equals(service.mode)) return service.paused ? "Camera paused" : "Camera sharing";
        return "Voice only";
    }

    private void refresh() {
        ui.removeCallbacks(poll);
        if (!alive() || dialog == null) return;
        GeminiService service = GeminiService.active;
        if (service == null) {
            if (displayedService != null) {
                showEnded(GeminiService.lastStatus.isEmpty() ? "Live ended." : GeminiService.lastStatus);
                return;
            }
            if (startingAt != 0) {
                if (!GeminiService.lastStatus.isEmpty()) {
                    startingAt = 0;
                    showEnded(GeminiService.lastStatus);
                } else if (SystemClock.elapsedRealtime() - startingAt >= START_TIMEOUT_MS) {
                    startingAt = 0;
                    a.stopService(new Intent(a, GeminiService.class));
                    showEnded("Live did not start. Please try again.");
                } else ui.postDelayed(poll, 250);
            }
            return;
        }
        if (displayedService != service) { showSession(service); return; }
        state.setText(service.status);
        state.setTextColor(service.muted ? ACCENT : GREEN);
        modeTitle.setText(modeName(service));
        long remaining = Math.max(0L, 600L - (SystemClock.elapsedRealtime() - service.started) / 1000L);
        clock.setText(String.format(Locale.US, "%d:%02d left", remaining / 60, remaining % 60));
        clock.setTextColor(remaining <= 60 ? RED : MUTED);
        String micAction = service.muted ? "Unmute microphone" : "Mute microphone";
        output.setText(service.speakerRequested()?"Use automatic audio output":"Use phone speaker");
        mute.setText(micAction);
        mute.setContentDescription(micAction);
        if (video != null) {
            String videoAction = service.paused ? "Resume sharing" : "Pause sharing";
            video.setText(videoAction);
            video.setContentDescription(videoAction);
        }
        Object request = service.request();
        if (request != displayedRequest) {
            displayedRequest = request;
            if (request != null) {
                reviewText.setText(service.pendingText.trim());
                approve.setEnabled(true);
                decline.setEnabled(true);
                approve.setAlpha(1f);
                decline.setAlpha(1f);
                review.setVisibility(View.VISIBLE);
                ScrollView scroll = bodyScroll;
                review.post(() -> {
                    if (dialog != null && displayedRequest == request && scroll == bodyScroll
                            && (review.getTop() < scroll.getScrollY()
                            || review.getBottom() > scroll.getScrollY() + scroll.getHeight())) {
                        scroll.scrollTo(0, review.getTop());
                    }
                });
            } else review.setVisibility(View.GONE);
        }
        String transcript = service.transcript();
        if (!transcript.equals(lastTranscript)) {
            boolean follow = !transcriptScroll.canScrollVertically(1);
            lastTranscript = transcript;
            ReplyText.bind(captions,transcript.trim().isEmpty() ? "Start speaking when the session is ready." : transcript,false);
            if (follow) transcriptScroll.post(() -> {
                if (transcriptScroll != null && captions != null)
                    transcriptScroll.scrollTo(0, Math.max(0, captions.getHeight() - transcriptScroll.getHeight()));
            });
        }
        ui.postDelayed(poll, 350);
    }

    private void showEnded(String reason) {
        if (displayedService != null) lastTranscript = displayedService.transcript();
        displayedService = null;
        displayedRequest = null;
        startingAt = 0;
        newDialog("Gemini Live", "Session ended", false);
        add(panel, label(reason, 18, TEXT, true));
        if (!lastTranscript.trim().isEmpty()) {
            space(panel, 13);
            add(panel, label("Session captions", 14, MUTED, true));
            space(panel, 8);
            TextView transcript = label(lastTranscript, 15, TEXT, false);
            ReplyText.bind(transcript,lastTranscript,false);
            transcript.setPadding(dp(14), dp(14), dp(14), dp(14));
            transcript.setBackground(Panels.rounded(a, CARD, 18));
            add(panel, transcript);
        }
        space(panel, 14);
        add(panel, button("Start another session", ACCENT, BG, this::showChooser));
    }

    private void newDialog(String title, String subtitle, boolean minimize) {
        dismissDialog();
        if (!alive()) return;
        dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Dialog current = dialog;
        dialog.setOnDismissListener(unused -> {
            if (dialog != current) return;
            dialog = null;
            ui.removeCallbacks(poll);
            if (startingAt == 0 && GeminiService.active == null) clearPendingStart();
        });
        ScrollView scroll = new ScrollView(a);
        bodyScroll = scroll;
        scroll.setFillViewport(false);
        LinearLayout sheet = column();
        sheet.setBackground(Panels.rounded(a, BG, 30));
        sheet.setClipToOutline(true);
        sheet.setPadding(dp(20), 0, dp(20), 0);
        sheet.addView(Panels.handle(a), MATCH, dp(20));
        LinearLayout header = Panels.head(a, title, current::dismiss);
        header.getChildAt(header.getChildCount() - 1).setContentDescription(minimize ? "Minimize Live panel" : "Close Live panel");
        add(sheet, header);
        panel = column();
        panel.setPadding(0, subtitle.isEmpty() ? 0 : dp(4), 0, dp(20));
        if (!subtitle.isEmpty()) {
            add(panel, label(subtitle, 14, MUTED, false));
            space(panel, 16);
        }
        scroll.addView(panel, MATCH, WRAP);
        add(sheet, scroll);
        current.setContentView(sheet);
        Panels.show(current, a, WRAP);
        video = null;
    }

    private void dismissDialog() {
        ui.removeCallbacks(poll);
        Dialog previous = dialog;
        dialog = null;
        if (previous != null) previous.dismiss();
    }

    void close() {
        destroyed = true;
        clearPendingStart();
        ui.removeCallbacksAndMessages(null);
        dismissDialog();
        displayedService = null;
        displayedRequest = null;
    }

    private boolean alive() { return !destroyed && !a.isFinishing() && !a.isDestroyed(); }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = Panels.label(a, value, size, color, bold);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private TextView button(String value, int fill, int color, Runnable click) {
        TextView view = label(value, 16, color, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(12), dp(10), dp(12), dp(10));
        view.setMinHeight(dp(48));
        Panels.press(view, fill, 14, value, click);
        return view;
    }

    private LinearLayout buttons(TextView first, TextView second) {
        LinearLayout row = Panels.box(a, true);
        row.addView(first, new LinearLayout.LayoutParams(0, WRAP, 1));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, WRAP, 1);
        right.leftMargin = dp(8);
        row.addView(second, right);
        return row;
    }

    private LinearLayout column() {
        return Panels.box(a, false);
    }

    private void add(LinearLayout layout, View view) { layout.addView(view, MATCH, WRAP); }
    private void space(LinearLayout layout, int height) { layout.addView(new View(a), MATCH, dp(height)); }
    private int dp(int n) { return Panels.dp(a, n); }

    private void toast(String message) {
        if (alive()) Toast.makeText(a, message, Toast.LENGTH_LONG).show();
    }
}
