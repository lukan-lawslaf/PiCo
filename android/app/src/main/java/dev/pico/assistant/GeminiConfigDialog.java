package dev.pico.assistant;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Collections;
import java.util.List;

/** Separate Google key and provider-scoped model inventory. All network and key work is off the UI thread. */
final class GeminiConfigDialog {
    private final Activity activity;
    private final GeminiSettings settings;
    private Dialog dialog;
    private EditText key;
    private TextView status, refresh, save;
    private GeminiChoice live, liveEffort, search, searchEffort, image, imageEffort;
    private GeminiModels inventory;
    private String verifiedInput = "", verifiedKey;
    private String wantedLive, wantedSearch, wantedImage, wantedLiveEffort, wantedSearchEffort, wantedImageEffort;
    private int revision;
    private boolean busy;
    private Runnable complete;

    GeminiConfigDialog(Activity activity) { this.activity = activity; settings = new GeminiSettings(activity); }

    void show() { show(() -> {}); }

    void show(Runnable complete) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        this.complete = complete;
        wantedLive = settings.model(); wantedSearch = settings.searchModel(); wantedImage = settings.imageModel();
        wantedLiveEffort = settings.liveEffort(); wantedSearchEffort = settings.searchEffort(); wantedImageEffort = settings.imageEffort();
        dialog = new Dialog(activity);
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout sheet = Panels.box(activity, false);
        sheet.setBackground(Panels.rounded(activity, Panels.BG, 30));
        sheet.setPadding(dp(20), 0, dp(20), dp(20));
        sheet.addView(Panels.handle(activity), -1, dp(20));
        sheet.addView(Panels.head(activity, "Google Gemini", dialog::dismiss), -1, -2);
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        LinearLayout body = Panels.box(activity, false);
        body.addView(copy("Choose models available to your Google API key for Live and Studio. Usage charges depend on your Google project."), -1, -2);
        body.addView(heading("Google API key"), -1, -2);
        key = new EditText(activity);
        key.setSingleLine(true);
        key.setTextColor(Panels.TEXT);
        key.setHintTextColor(Panels.SUB);
        key.setTextSize(15);
        key.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setHint(settings.saved() ? "Saved · leave blank to keep" : "Enter your API key");
        key.setBackground(Panels.rounded(activity, Panels.CARD, 14));
        key.setPadding(dp(16), dp(12), dp(16), dp(12));
        key.setMinimumHeight(dp(52));
        key.setContentDescription("Gemini API key");
        body.addView(key, -1, -2);
        refresh = action("Verify and load models", false, this::refresh);
        addSpaced(body, refresh, 8);
        status = copy("Verify the key to load compatible models.");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addSpaced(body, status, 4);

        body.addView(heading("Live"), -1, -2);
        live = new GeminiChoice(activity, "Live model");
        body.addView(live.view, -1, -2);
        liveEffort = new GeminiChoice(activity, "Live reasoning effort");
        body.addView(fieldLabel("Reasoning effort"), -1, -2);
        body.addView(liveEffort.view, -1, -2);
        body.addView(copy("Higher reasoning may increase response time and token usage."), -1, -2);

        body.addView(heading("Google Studio"), -1, -2);
        search = new GeminiChoice(activity, "Google Search model");
        body.addView(fieldLabel("Grounded search"), -1, -2);
        body.addView(search.view, -1, -2);
        searchEffort = new GeminiChoice(activity, "Search reasoning effort");
        body.addView(fieldLabel("Reasoning effort"), -1, -2);
        body.addView(searchEffort.view, -1, -2);
        image = new GeminiChoice(activity, "Image generation and editing model");
        body.addView(fieldLabel("Image generation and editing"), -1, -2);
        body.addView(image.view, -1, -2);
        imageEffort = new GeminiChoice(activity, "Image reasoning effort");
        body.addView(fieldLabel("Reasoning effort"), -1, -2);
        body.addView(imageEffort.view, -1, -2);
        body.addView(copy("Model discovery checks availability in Google's catalog. The project may still have tier, billing or quota restrictions."), -1, -2);

        if (settings.saved()) {
            TextView remove = action("Remove Google API key", false, this::remove);
            remove.setTextColor(Panels.DANGER);
            addSpaced(body, remove, 12);
        }
        scroll.addView(body);
        sheet.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        save = action("Save settings", true, this::save);
        addSpaced(sheet, save, 12);

        live.onChange(() -> { wantedLive = live.value(); updateEfforts(liveEffort, live.value(), GeminiModels.Purpose.LIVE, wantedLiveEffort); wantedLiveEffort = liveEffort.value(); });
        search.onChange(() -> { wantedSearch = search.value(); updateEfforts(searchEffort, search.value(), GeminiModels.Purpose.SEARCH, wantedSearchEffort); wantedSearchEffort = searchEffort.value(); });
        liveEffort.onChange(() -> wantedLiveEffort = liveEffort.value());
        searchEffort.onChange(() -> wantedSearchEffort = searchEffort.value());
        image.onChange(() -> { wantedImage = image.value(); updateEfforts(imageEffort, image.value(), GeminiModels.Purpose.IMAGE, wantedImageEffort); wantedImageEffort = imageEffort.value(); });
        imageEffort.onChange(() -> wantedImageEffort = imageEffort.value());
        key.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                revision++;
                busy = false;
                inventory = null;
                verifiedKey = null;
                load(null);
                setBusy(false);
                status("Verify the key to load compatible models.", false);
            }
            public void afterTextChanged(Editable text) {}
        });
        sheet.setFocusableInTouchMode(true);
        sheet.requestFocus();
        dialog.setContentView(sheet);
        dialog.setOnDismissListener(unused -> { revision++; verifiedKey = null; });
        Panels.show(dialog, activity, dp(790));
        load(null);
        setBusy(false);
        if (settings.saved()) refresh();
    }

    private void refresh() {
        if (busy) return;
        String input = key.getText().toString().trim();
        if (input.isEmpty() && !settings.saved()) { key.setError("Enter your API key"); return; }
        int request = ++revision;
        setBusy(true);
        status("Checking Google's model catalog…", false);
        worker(() -> {
            try {
                String actual = input.isEmpty() ? settings.key() : input;
                GeminiModels models;
                String cachedError = null;
                try { models = GeminiModels.fetch(actual); }
                catch (GeminiModels.Failure unavailable) {
                    models = input.isEmpty() && unavailable.canUseCached ? settings.catalog() : null;
                    if (models == null) throw unavailable;
                    cachedError = unavailable.getMessage();
                }
                GeminiModels result = models;
                String error = cachedError;
                activity.runOnUiThread(() -> {
                    if (!current(request)) return;
                    verifiedInput = input;
                    verifiedKey = actual;
                    inventory = result;
                    load(result);
                    setBusy(false);
                    status(error == null ? "Listed by Google · " + result.choices(GeminiModels.Purpose.LIVE).size() + " Live, "
                            + result.choices(GeminiModels.Purpose.SEARCH).size() + " Search, " + result.choices(GeminiModels.Purpose.IMAGE).size() + " Image"
                            : "Saved model list · " + error, error != null);
                });
            } catch (Exception failed) {
                String message = failed instanceof GeminiModels.Failure ? failed.getMessage() : "Could not read the Google API key. Check it and try again.";
                activity.runOnUiThread(() -> {
                    if (!current(request)) return;
                    inventory = null; verifiedKey = null; load(null); setBusy(false); status(message, true);
                });
            }
        });
    }

    private void load(GeminiModels models) {
        modelOptions(live, models, GeminiModels.Purpose.LIVE, wantedLive);
        modelOptions(search, models, GeminiModels.Purpose.SEARCH, wantedSearch);
        modelOptions(image, models, GeminiModels.Purpose.IMAGE, wantedImage);
        updateEfforts(liveEffort, live.value(), GeminiModels.Purpose.LIVE, wantedLiveEffort);
        updateEfforts(searchEffort, search.value(), GeminiModels.Purpose.SEARCH, wantedSearchEffort);
        updateEfforts(imageEffort, image.value(), GeminiModels.Purpose.IMAGE, wantedImageEffort);
    }

    private void modelOptions(GeminiChoice target, GeminiModels models, GeminiModels.Purpose purpose, String preferred) {
        List<String> choices = models == null ? Collections.emptyList() : models.choices(purpose);
        target.setEmptyLabel(models == null ? "Verify key to load models" : choices.isEmpty() ? "No compatible models available" : "Choose a model");
        target.options(choices, preferred);
    }

    private void updateEfforts(GeminiChoice choice, String model, GeminiModels.Purpose purpose, String requested) {
        List<String> choices = GeminiModels.efforts(model, purpose);
        choice.options(choices, choices.contains(requested) ? requested : GeminiModels.DEFAULT);
    }

    private void save() {
        if (busy || inventory == null || !verifiedInput.equals(key.getText().toString().trim())) return;
        String input = verifiedInput, actual = verifiedKey;
        String liveModel = live.value(), searchModel = search.value(), imageModel = image.value();
        String liveReasoning = liveEffort.value(), searchReasoning = searchEffort.value(), imageReasoning = imageEffort.value();
        GeminiModels models = inventory;
        int request = ++revision;
        setBusy(true);
        worker(() -> {
            try {
                if (input.isEmpty() && !actual.equals(settings.key())) throw new GeminiModels.Failure("Google key changed. Refresh before saving.");
                settings.saveVerified(input, models, liveModel, liveReasoning, searchModel, searchReasoning, imageModel, imageReasoning);
                activity.runOnUiThread(() -> {
                    if (!current(request)) return;
                    dialog.dismiss();
                    toast("Google Gemini settings saved.");
                    complete.run();
                });
            } catch (Exception failed) {
                activity.runOnUiThread(() -> {
                    if (!current(request)) return;
                    setBusy(false); status("Couldn't save Gemini settings. Refresh models and try again.", true);
                });
            }
        });
    }

    private void remove() {
        if (busy) return;
        new android.app.AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Remove Google API key?").setMessage("Live and Studio will need a new key to connect to Google.")
                .setNegativeButton("Cancel", null).setPositiveButton("Remove", (unused, which) -> {
                    if (GeminiService.active != null) GeminiService.active.end("Key removed.");
                    int request = ++revision;
                    setBusy(true);
                    worker(() -> {
                        try {
                            settings.clear();
                            activity.runOnUiThread(() -> { if (current(request)) { dialog.dismiss(); toast("Google API key removed."); complete.run(); } });
                        } catch (Exception failed) {
                            activity.runOnUiThread(() -> { if (current(request)) { setBusy(false); status("Could not remove the Google API key.", true); } });
                        }
                    });
                }).show();
    }

    private void setBusy(boolean value) {
        busy = value;
        key.setEnabled(!value);
        refresh.setText(value ? "Checking…" : "Verify and load models");
        refresh.setEnabled(!value);
        refresh.setAlpha(value ? .55f : 1f);
        save.setEnabled(!value && inventory != null);
        save.setAlpha(save.isEnabled() ? 1f : .45f);
    }

    private void status(String message, boolean warning) { status.setText(message); status.setTextColor(warning ? Panels.DANGER : Panels.SUB); }
    private boolean current(int request) { return request == revision && dialog.isShowing() && !activity.isFinishing() && !activity.isDestroyed(); }
    private void worker(Runnable runnable) { Thread t = new Thread(runnable, "Pico-Google-models"); t.setDaemon(true); t.start(); }
    private void toast(String message) { Toast.makeText(activity, message, Toast.LENGTH_LONG).show(); }
    private int dp(int n) { return Panels.dp(activity, n); }
    private TextView heading(String text) {
        TextView view = Panels.label(activity, text, 14, Panels.SUB, true);
        view.setPadding(dp(4), dp(24), 0, dp(8));
        return view;
    }
    private TextView fieldLabel(String text) {
        TextView view = Panels.label(activity, text, 14, Panels.SUB, false);
        view.setPadding(dp(4), dp(10), 0, dp(6));
        return view;
    }
    private TextView copy(String text) {
        TextView view = Panels.label(activity, text, 14, Panels.SUB, false);
        view.setPadding(dp(4), dp(8), dp(4), dp(4));
        return view;
    }
    private TextView action(String text, boolean primary, Runnable click) {
        TextView view = Panels.label(activity, text, 16, primary ? Panels.BG : Panels.ACCENT, true);
        view.setGravity(android.view.Gravity.CENTER);
        view.setMinimumHeight(dp(52));
        view.setPadding(dp(12), dp(10), dp(12), dp(10));
        Panels.press(view, primary ? Panels.ACCENT : Panels.CARD, 14, null, click);
        return view;
    }
    private void addSpaced(LinearLayout parent, View view, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(gap);
        parent.addView(view, params);
    }
}
