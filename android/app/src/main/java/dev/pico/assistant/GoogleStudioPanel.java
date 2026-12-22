package dev.pico.assistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Explicit, independent Google Search and image workflows. UI methods run on the main thread. */
final class GoogleStudioPanel {
    private static final int SEARCH = 0, CREATE = 1, EDIT = 2;
    private static final int PICK_IMAGE = 16400, SAVE_IMAGE = 16401;
    private final Activity activity;
    private final ArrayList<Dialog> dialogs = new ArrayList<>();
    private GoogleStudio active;
    private Form form;
    private int generation;
    private byte[] pendingSave;

    GoogleStudioPanel(Activity activity) { this.activity = activity; }

    void show() {
        if (!alive() || !dialogs.isEmpty()) return;
        if (!new GeminiSettings(activity).saved()) {
            new GeminiConfigDialog(activity).show(this::show);
            return;
        }
        Dialog menu = new Dialog(activity);
        LinearLayout sheet = sheet(menu, "Google Studio");
        sheet.addView(label("Search with sources, generate images, or edit a photo."));
        LinearLayout group = Panels.group(sheet, null);
        Panels.link(group, "search", Panels.BLUE, "Google Search", "Grounded answers with web citations", () -> { menu.dismiss(); showForm(SEARCH); });
        Panels.link(group, "spark", Panels.LILAC, "Generate an image", "Create an image from a prompt", () -> { menu.dismiss(); showForm(CREATE); });
        Panels.link(group, "gallery", Panels.MINT, "Edit an image", "Make changes to a selected photo", () -> { menu.dismiss(); showForm(EDIT); });
        displaySheet(menu, sheet, -2, null);
    }

    private final class Form {
        final int mode;
        final GeminiChoice model, effort;
        final EditText prompt;
        final TextView attachment, refresh, status, review;
        Dialog dialog;
        ScrollView scroll;
        Uri image;
        GeminiModels catalog;
        String preference, reasoning;
        boolean loading;
        int request;

        Form(int mode) {
            this.mode = mode;
            GeminiSettings settings = new GeminiSettings(activity);
            preference = mode == SEARCH ? settings.searchModel() : settings.imageModel();
            reasoning = mode == SEARCH ? settings.searchEffort() : settings.imageEffort();
            model = new GeminiChoice(activity, mode == SEARCH ? "Google Search model" : "Image model");
            effort = new GeminiChoice(activity, mode == SEARCH ? "Search reasoning effort" : "Image reasoning effort");
            prompt = new EditText(activity);
            prompt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            prompt.setHint(mode == SEARCH ? "What would you like to look up?"
                    : mode == EDIT ? "Describe the changes to make" : "Describe the image to create");
            prompt.setTextColor(Panels.TEXT);
            prompt.setHintTextColor(Panels.SUB);
            prompt.setTextSize(16);
            prompt.setPadding(dp(16), dp(14), dp(16), dp(14));
            prompt.setBackground(Panels.rounded(activity, Panels.CARD, 14));
            prompt.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
            prompt.setMinLines(3);
            prompt.setMaxLines(7);
            attachment = button("Choose an image", false, () -> chooseImage(this));
            refresh = button("Refresh available models", false, () -> refreshModels(this));
            status = label("");
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            review = button("Review request", true, () -> confirm(this));
            model.onChange(() -> {
                preference = model.value();
                configureEffort(this);
                reasoning = effort.value();
                if (catalog != null) {
                    status.setTextColor(Panels.SUB);
                    status.setText("Listed by Google · " + catalog.choices(purpose()).size() + " compatible models");
                }
                setReviewEnabled(this);
            });
            effort.onChange(() -> reasoning = effort.value());
        }

        GeminiModels.Purpose purpose() { return mode == SEARCH ? GeminiModels.Purpose.SEARCH : GeminiModels.Purpose.IMAGE; }
    }

    private void showForm(int mode) {
        Form current = new Form(mode);
        form = current;
        current.dialog = new Dialog(activity);
        LinearLayout shell = sheet(current.dialog, title(mode));
        LinearLayout body = Panels.box(activity, false);
        body.addView(label("Model"));
        body.addView(current.model.view);
        body.addView(current.status);
        body.addView(current.refresh);
        body.addView(label("Reasoning effort"));
        body.addView(current.effort.view);
        body.addView(label(mode == SEARCH
                ? "Google Search may be billable. Reasoning effort can affect token usage and response time."
                : "Image generation is a paid API. Charges depend on the selected model and Google project."));
        if (mode == EDIT) {
            body.addView(current.attachment);
        }
        body.addView(label(mode == SEARCH ? "Search query" : "Image prompt"));
        body.addView(current.prompt);
        body.addView(label(mode == EDIT
                ? "Your prompt and selected image will be sent to Google only after you confirm."
                : "Your prompt will be sent to Google only after you confirm."));
        body.addView(label("Catalog availability alone does not guarantee quota or billing access."));
        current.scroll = scroll(body);
        shell.addView(current.scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        shell.addView(current.review);
        displaySheet(current.dialog, shell, dp(650), () -> { if (form == current) form = null; });
        current.dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        refreshModels(current);
    }

    private void refreshModels(Form current) {
        if (form != current || current.loading) return;
        current.loading = true;
        current.catalog = null;
        int request = ++current.request;
        current.model.setEmptyLabel("Checking model access…");
        current.model.options(Collections.emptyList(), "");
        configureEffort(current);
        current.status.setTextColor(Panels.SUB);
        current.status.setText("Loading Google's model list…");
        current.refresh.setEnabled(false);
        current.refresh.setAlpha(.55f);
        setReviewEnabled(current);
        Thread worker = new Thread(() -> {
            try {
                GeminiSettings settings = new GeminiSettings(activity);
                String key = settings.key();
                GeminiModels models = GeminiModels.fetch(key);
                settings.cacheModels(key, models);
                activity.runOnUiThread(() -> {
                    if (!liveForm(current, request)) return;
                    current.catalog = models;
                    List<String> choices = models.choices(current.purpose());
                    current.model.setEmptyLabel(choices.isEmpty() ? "No compatible models" : "Choose a model");
                    current.model.options(choices, current.preference);
                    configureEffort(current);
                    current.status.setTextColor(Panels.SUB);
                    current.status.setText(choices.isEmpty() ? "Google did not list a compatible model for this feature. Check your project and refresh."
                            : current.model.value().isEmpty() ? "The previous selection is unavailable. Choose from " + choices.size() + " compatible models."
                            : "Listed by Google · " + choices.size() + " compatible models");
                    finishRefresh(current);
                });
            } catch (Exception failure) {
                String reason = failure instanceof GeminiModels.Failure ? failure.getMessage() : "Could not verify model access. Check your saved Google key.";
                activity.runOnUiThread(() -> {
                    if (!liveForm(current, request)) return;
                    current.model.setEmptyLabel("Refresh to load models");
                    current.status.setTextColor(Panels.DANGER);
                    current.status.setText(reason);
                    finishRefresh(current);
                });
            }
        }, "Pico-Studio-models");
        worker.setDaemon(true);
        worker.start();
    }

    private boolean liveForm(Form current, int request) { return alive() && form == current && current.request == request; }

    private void finishRefresh(Form current) {
        current.loading = false;
        current.refresh.setEnabled(true);
        current.refresh.setAlpha(1f);
        setReviewEnabled(current);
    }

    private void configureEffort(Form current) {
        List<String> choices = GeminiModels.efforts(current.model.value(), current.purpose());
        current.effort.options(choices, choices.contains(current.reasoning) ? current.reasoning : GeminiModels.DEFAULT);
    }

    private void setReviewEnabled(Form current) {
        boolean enabled = current.catalog != null && current.catalog.contains(current.purpose(), current.model.value()) && !current.loading;
        current.review.setEnabled(enabled);
        current.review.setAlpha(enabled ? 1f : .45f);
    }

    private void chooseImage(Form current) {
        if (form != current) return;
        try {
            activity.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), PICK_IMAGE);
        } catch (RuntimeException unavailable) { toast("Android's image picker is unavailable."); }
    }

    private void confirm(Form current) {
        String model = current.model.value();
        String effort = current.effort.value();
        String prompt = current.prompt.getText().toString().trim();
        Uri image = current.image;
        if (prompt.isEmpty()) { current.prompt.setError("Enter your prompt"); return; }
        if (current.catalog == null || !current.catalog.contains(current.purpose(), model)) { toast("Choose a verified Gemini model first."); return; }
        if (current.mode == EDIT && image == null) { toast("Choose the image to edit first."); return; }
        String payment = current.mode == SEARCH
                ? "Grounded search may use billable requests depending on your Google project and selected model."
                : "This generates a paid image and may incur charges. Check your Google project before continuing.";
        Dialog confirm = new Dialog(activity);
        LinearLayout shell = sheet(confirm, "Review request");
        LinearLayout details = Panels.box(activity, false);
        LinearLayout summary = Panels.group(details, null);
        TextView selected = Panels.label(activity, model + "  ·  " + effort, 15, Panels.TEXT, true);
        selected.setPadding(dp(16), dp(14), dp(16), dp(14));
        summary.addView(selected,-1,-2);
        details.addView(label(image == null ? "Google will receive your prompt." : "Google will receive your prompt and selected image."));
        details.addView(label(payment));
        shell.addView(scroll(details), new LinearLayout.LayoutParams(-1,-2,1));
        shell.addView(button("Send to Google", true, ()->{
            confirm.dismiss();
            if(form == current && current.dialog.isShowing() && active == null) submit(current, model, effort, prompt, image);
        }));
        displaySheet(confirm,shell,-2,null);
    }

    private void submit(Form current, String model, String effort, String prompt, Uri image) {
        final int mode = current.mode;
        final GoogleStudio studio = new GoogleStudio(activity);
        active = studio;
        final int token = ++generation;
        LinearLayout body = column();
        body.addView(label(mode == SEARCH ? "Searching with Google…" : "Generating the image…"));
        ProgressBar loading = new ProgressBar(activity);
        body.addView(loading, new LinearLayout.LayoutParams(dp(44), dp(44)));
        AlertDialog progress = display(alert().setTitle(title(mode)).setView(body)
                .setNegativeButton("Cancel", (dialog, which) -> cancel(studio)), null);
        progress.setOnCancelListener(dialog -> cancel(studio));
        Thread worker = new Thread(() -> {
            try {
                new GeminiSettings(activity).saveStudio(current.purpose(), model, effort);
                if (mode == SEARCH) {
                    String answer = studio.search(model, effort, prompt);
                    String suggestions = studio.searchSuggestions();
                    activity.runOnUiThread(() -> complete(studio, token, progress, () -> { current.dialog.dismiss(); showSearch(answer, suggestions); }));
                } else {
                    byte[] result = studio.create(model, effort, prompt, image);
                    activity.runOnUiThread(() -> complete(studio, token, progress, () -> { current.dialog.dismiss(); showImage(result); }));
                }
            } catch (Exception failed) {
                String reason = failed instanceof GoogleStudio.Failure
                        ? failed.getMessage() : "Gemini could not complete this request.";
                boolean unavailable = failed instanceof GoogleStudio.Failure && ((GoogleStudio.Failure) failed).unavailableModel;
                activity.runOnUiThread(() -> complete(studio, token, progress, () -> {
                    if (unavailable && current.catalog != null) {
                        current.preference = "";
                        current.model.setEmptyLabel("Choose a different model");
                        current.model.options(current.catalog.choices(current.purpose()), "");
                        setReviewEnabled(current);
                    }
                    current.status.setTextColor(Panels.DANGER);
                    current.status.setText(model + " · " + reason);
                    if (unavailable) configureEffort(current);
                    current.scroll.post(() -> current.scroll.smoothScrollTo(0,0));
                }));
            }
        }, "Pico-Google-Studio");
        worker.setDaemon(true);
        worker.start();
    }

    private void cancel(GoogleStudio studio) {
        if (active != studio) return;
        active = null;
        generation++;
        studio.cancel();
    }

    private void complete(GoogleStudio studio, int token, AlertDialog progress, Runnable showResult) {
        if (!alive() || active != studio || generation != token) return;
        active = null;
        progress.dismiss();
        showResult.run();
    }

    private void showSearch(String answer, String suggestions) {
        LinearLayout body = column();
        TextView response = label("");
        response.setText(linkSources(answer));
        response.setTextIsSelectable(true);
        response.setMovementMethod(LinkMovementMethod.getInstance());
        body.addView(response);
        final WebView widget;
        if (suggestions != null && !suggestions.isEmpty()) {
            widget = new WebView(activity);
            WebSettings settings = widget.getSettings();
            settings.setJavaScriptEnabled(false);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setDomStorageEnabled(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            settings.setBlockNetworkLoads(true);
            widget.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    if (request.isForMainFrame() && request.hasGesture()) openWeb(request.getUrl().toString());
                    return true;
                }
                @Override public boolean shouldOverrideUrlLoading(WebView view, String url) { return true; }
            });
            widget.loadDataWithBaseURL(null, suggestions, "text/html", "UTF-8", null);
            body.addView(widget, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(128)));
        } else widget = null;
        display(alert().setTitle("Google Search results").setView(scroll(body))
                .setPositiveButton("Done", null), () -> { if (widget != null) widget.destroy(); });
    }

    private SpannableString linkSources(String answer) {
        SpannableString text = new SpannableString(answer);
        int sources = answer.lastIndexOf("\n\nSources\n");
        if (sources >= 0) {
            Matcher matcher = Pattern.compile("(?im)^https://[^\\s]+$").matcher(answer);
            matcher.region(sources, answer.length());
            while (matcher.find()) {
                String url = GoogleStudio.safeWebUrl(matcher.group());
                if (url == null) continue;
                text.setSpan(new ClickableSpan() {
                    @Override public void onClick(View view) { openWeb(url); }
                }, matcher.start(), matcher.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return text;
    }

    private void openWeb(String value) {
        String url = GoogleStudio.safeWebUrl(value);
        if (url == null) return;
        try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (RuntimeException unavailable) { toast("There is no browser available to open that link."); }
    }

    private void showImage(byte[] bytes) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / options.inSampleSize > 1280) options.inSampleSize *= 2;
        Bitmap preview = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (preview == null) { toast("Could not open the generated image."); return; }
        ImageView image = new ImageView(activity);
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImageBitmap(preview);
        LinearLayout body = column();
        body.addView(image, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AlertDialog result = display(alert().setTitle("Generated image").setView(scroll(body))
                .setPositiveButton("Save image", null).setNegativeButton("Done", null), () -> {
                    image.setImageDrawable(null);
                    preview.recycle();
                });
        result.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> saveImage(bytes, bounds.outMimeType, view));
    }

    private void saveImage(byte[] bytes, String mime, View button) {
        if (Build.VERSION.SDK_INT >= 29) {
            button.setEnabled(false);
            String name = fileName(mime);
            ContentResolver resolver = activity.getContentResolver();
            Thread writer = new Thread(() -> {
                Uri output = null;
                boolean saved = false;
                try {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                    values.put(MediaStore.Images.Media.MIME_TYPE, mime);
                    values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Pico");
                    values.put(MediaStore.Images.Media.IS_PENDING, 1);
                    output = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
                    if (output == null) throw new IOException();
                    write(resolver, output, bytes);
                    ContentValues publish = new ContentValues();
                    publish.put(MediaStore.Images.Media.IS_PENDING, 0);
                    if (resolver.update(output, publish, null, null) != 1) throw new IOException();
                    saved = true;
                } catch (Exception failed) {
                    if (output != null) try { resolver.delete(output, null, null); } catch (RuntimeException ignored) { }
                }
                final boolean success = saved;
                activity.runOnUiThread(() -> {
                    if (alive()) {
                        button.setEnabled(true);
                        toast(success ? "Image saved in Pictures/Pico." : "Could not save the image.");
                    }
                });
            }, "Pico-Google-image-save");
            writer.start();
        } else {
            pendingSave = bytes;
            try {
                activity.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType(mime)
                        .putExtra(Intent.EXTRA_TITLE, fileName(mime)), SAVE_IMAGE);
            } catch (RuntimeException unavailable) {
                pendingSave = null;
                toast("Android's save picker is unavailable.");
            }
        }
    }

    private static void write(ContentResolver resolver, Uri output, byte[] bytes) throws IOException {
        try (OutputStream stream = resolver.openOutputStream(output, "w")) {
            if (stream == null) throw new IOException();
            stream.write(bytes);
        }
    }

    private static String fileName(String mime) {
        String extension = "image/jpeg".equals(mime) ? ".jpg" : "image/webp".equals(mime) ? ".webp" : ".png";
        return "Pico-" + System.currentTimeMillis() + extension;
    }

    boolean result(int requestCode, int resultCode, Intent data) {
        if (requestCode == PICK_IMAGE) {
            if (form != null && form.mode == EDIT && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                form.image = data.getData();
                form.attachment.setText("Image selected · Change");
            }
            return true;
        }
        if (requestCode == SAVE_IMAGE) {
            byte[] bytes = pendingSave;
            pendingSave = null;
            if (bytes != null && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                Uri destination = data.getData();
                ContentResolver resolver = activity.getContentResolver();
                new Thread(() -> {
                    boolean saved = false;
                    try { write(resolver, destination, bytes); saved = true; } catch (Exception ignored) { }
                    final boolean success = saved;
                    activity.runOnUiThread(() -> { if (alive()) toast(success ? "Image saved." : "Could not save the image."); });
                }, "Pico-Google-image-document").start();
            }
            return true;
        }
        return false;
    }

    void close() {
        if (active != null) cancel(active);
        generation++;
        form = null;
        pendingSave = null;
        for (Dialog dialog : new ArrayList<>(dialogs)) dialog.dismiss();
        dialogs.clear();
    }

    private AlertDialog display(AlertDialog.Builder builder, Runnable dismissed) {
        AlertDialog dialog = builder.create();
        dialogs.add(dialog);
        dialog.setOnDismissListener(ignored -> {
            dialogs.remove(dialog);
            if (dismissed != null) dismissed.run();
        });
        dialog.show();
        return dialog;
    }

    private AlertDialog.Builder alert() { return new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert); }

    private LinearLayout sheet(Dialog dialog, String title) {
        LinearLayout shell = Panels.box(activity, false);
        shell.setBackground(Panels.rounded(activity, Panels.BG, 30));
        shell.setPadding(dp(20), 0, dp(20), dp(20));
        shell.addView(Panels.handle(activity), -1, dp(20));
        shell.addView(Panels.head(activity, title, dialog::dismiss), -1, -2);
        shell.setFocusableInTouchMode(true);
        shell.requestFocus();
        return shell;
    }

    private void displaySheet(Dialog dialog, LinearLayout sheet, int height, Runnable dismissed) {
        dialogs.add(dialog);
        dialog.setOnDismissListener(ignored -> {
            dialogs.remove(dialog);
            if (dismissed != null) dismissed.run();
        });
        dialog.setContentView(sheet);
        Panels.show(dialog, activity, height);
    }

    private TextView button(String text, boolean primary, Runnable action) {
        TextView view = Panels.label(activity, text, 16, primary ? Panels.BG : Panels.ACCENT, true);
        view.setGravity(android.view.Gravity.CENTER);
        view.setMinimumHeight(dp(52));
        view.setPadding(dp(16), dp(12), dp(16), dp(12));
        Panels.press(view, primary ? Panels.ACCENT : Panels.CARD, 14, null, action);
        return view;
    }

    private LinearLayout column() {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(12), dp(20), dp(12));
        return body;
    }

    private TextView label(String text) {
        TextView view = Panels.label(activity, text, 15, Panels.SUB, false);
        view.setPadding(0, dp(9), 0, dp(9));
        return view;
    }

    private ScrollView scroll(View body) {
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(body);
        scroll.setFillViewport(true);
        return scroll;
    }

    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    private boolean alive() { return !activity.isFinishing() && !activity.isDestroyed(); }
    private void toast(String text) { Toast.makeText(activity, text, Toast.LENGTH_LONG).show(); }
    private static String title(int mode) { return mode == SEARCH ? "Google Search" : mode == EDIT ? "Edit an image" : "Generate an image"; }
}
