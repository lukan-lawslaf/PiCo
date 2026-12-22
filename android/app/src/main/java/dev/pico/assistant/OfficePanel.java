package dev.pico.assistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;

/** Android document intake, local preview, explicit send consent, and local export. */
final class OfficePanel {
    private static final int PICK_DOCUMENT = 16300;
    private static final int SAVE_DOCUMENT = 16301;
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final int INK = 0xfff6f5ff;
    private static final int MUTED = 0xffb4b0cf;

    private enum Step { IDLE, PICK, READ, REVIEW, PREPARE, SAVE, WRITE }

    private final Activity activity;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(work -> {
        Thread thread = new Thread(work, "Pico-office-panel");
        thread.setDaemon(true);
        return thread;
    });
    private Step step = Step.IDLE;
    private Future<?> running;
    private AlertDialog dialog;
    private BiConsumer<String, String> send;
    private String question;
    private byte[] exportBytes;
    private long generation;
    private boolean closed;

    OfficePanel(Activity activity) {
        this.activity = activity;
    }

    void pick(String currentQuestion, BiConsumer<String, String> send) {
        if (!available()) return;
        this.send = send;
        question = currentQuestion == null || currentQuestion.trim().isEmpty()
                ? "Summarize this document." : currentQuestion;
        step = Step.PICK;
        Intent choose = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, OfficeFiles.mimeTypes())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivityForResult(choose, PICK_DOCUMENT);
        } catch (ActivityNotFoundException failure) {
            reset();
            toast("No document picker is available.");
        }
    }

    void export(String extension, String title, String text) {
        if (!available()) return;
        final String mime;
        try {
            mime = OfficeFiles.mime(extension);
        } catch (IllegalArgumentException invalid) {
            toast("Unsupported export format.");
            return;
        }
        final String filename = filename(title, extension);
        step = Step.PREPARE;
        showProgress("Preparing document", "Creating the file on this device…", true);
        long token = ++generation;
        running = worker.submit(() -> {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                OfficeFiles.write(bytes, extension, title, text);
                byte[] file = bytes.toByteArray();
                post(token, () -> chooseDestination(file, mime, filename));
            } catch (IOException | RuntimeException failure) {
                failed(token, "Couldn’t create this document.", failure);
            }
        });
    }

    private void chooseDestination(byte[] bytes, String mime, String filename) {
        dismissDialog();
        exportBytes = bytes;
        running = null;
        step = Step.SAVE;
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mime)
                .putExtra(Intent.EXTRA_TITLE, filename)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            activity.startActivityForResult(save, SAVE_DOCUMENT);
        } catch (ActivityNotFoundException failure) {
            reset();
            toast("No save location picker is available.");
        }
    }

    boolean result(int code, int result, Intent data) {
        if (code != PICK_DOCUMENT && code != SAVE_DOCUMENT) return false;
        if (closed) return true;
        Step expected = code == PICK_DOCUMENT ? Step.PICK : Step.SAVE;
        if (step != expected) return true;
        Uri uri = data == null ? null : data.getData();
        if (result != Activity.RESULT_OK || uri == null) {
            reset();
            return true;
        }
        if (code == PICK_DOCUMENT) read(uri);
        else writeTo(uri);
        return true;
    }

    private void read(Uri uri) {
        step = Step.READ;
        showProgress("Reading document", "Extracting the document text on this device…", true);
        long token = ++generation;
        running = worker.submit(() -> {
            try {
                String text = OfficeFiles.read(activity.getApplicationContext(), uri);
                post(token, () -> review(text));
            } catch (IOException | RuntimeException failure) {
                failed(token, "Couldn’t read this document.", failure);
            }
        });
    }

    private void review(String content) {
        dismissDialog();
        running = null;
        if (content.trim().isEmpty()) {
            reset();
            toast("The selected document contains no extractable text.");
            return;
        }
        step = Step.REVIEW;
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(22), dp(10), dp(22), dp(2));
        TextView disclosure = label("Pico extracted this text locally. Review the text and question before sending them to your configured online provider.", 15, INK);
        panel.addView(disclosure, MATCH, WRAP);
        TextView questionLabel = label("Question", 13, MUTED);
        questionLabel.setPadding(0, dp(14), 0, dp(2));
        panel.addView(questionLabel, MATCH, WRAP);
        EditText field = new EditText(activity);
        field.setTextColor(INK);
        field.setTextSize(16);
        field.setHint("Ask about this document");
        field.setContentDescription("Question about the document");
        field.setMinLines(2);
        field.setMaxLines(3);
        field.setGravity(Gravity.TOP | Gravity.START);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4000)});
        field.setText(question);
        panel.addView(field, MATCH, WRAP);
        TextView textLabel = label("Extracted text", 13, MUTED);
        textLabel.setPadding(0, dp(12), 0, dp(6));
        panel.addView(textLabel, MATCH, WRAP);
        ScrollView preview = new ScrollView(activity);
        preview.setBackgroundColor(0xff191a34);
        TextView text = label(content, 15, INK);
        text.setPadding(dp(12), dp(12), dp(12), dp(12));
        text.setTextIsSelectable(true);
        preview.addView(text, MATCH, WRAP);
        int previewHeight = Math.max(100, Math.min(240,
                activity.getResources().getConfiguration().screenHeightDp / 3));
        panel.addView(preview, MATCH, dp(previewHeight));

        AlertDialog confirm = new AlertDialog.Builder(activity).setTitle("Review document upload")
                .setView(panel).setNegativeButton("Cancel", (ignored, which) -> reset())
                .setPositiveButton("Send online", null).create();
        dialog = confirm;
        panel.setFocusableInTouchMode(true);
        confirm.setOnCancelListener(ignored -> reset());
        confirm.setOnShowListener(ignored -> {
            panel.requestFocus();
            confirm.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String entered = field.getText().toString().trim();
                if (entered.isEmpty()) {
                    field.setError("Enter a question.");
                    return;
                }
                BiConsumer<String, String> callback = send;
                reset();
                if (callback != null) callback.accept(entered, content);
            });
        });
        confirm.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        confirm.show();
    }

    private void writeTo(Uri uri) {
        byte[] bytes = exportBytes;
        exportBytes = null;
        if (bytes == null) {
            reset();
            toast("Document export expired. Try again.");
            return;
        }
        step = Step.WRITE;
        showProgress("Saving document", "Writing your selected file…", false);
        long token = ++generation;
        running = worker.submit(() -> {
            try (OutputStream out = activity.getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("Couldn’t open the selected save location.");
                for (int offset = 0; offset < bytes.length; offset += 8192) {
                    if (Thread.currentThread().isInterrupted()) throw new IOException("Document save canceled.");
                    out.write(bytes, offset, Math.min(8192, bytes.length - offset));
                }
                out.flush();
            } catch (IOException | RuntimeException failure) {
                failed(token, "Couldn’t save the document.", failure);
                return;
            }
            post(token, () -> {
                reset();
                toast("Document saved.");
            });
        });
    }

    private void showProgress(String title, String message, boolean cancellable) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity).setTitle(title).setMessage(message).setCancelable(cancellable);
        if (cancellable) builder.setNegativeButton("Cancel", (ignored, which) -> abort());
        AlertDialog progress = builder.create();
        if (cancellable) progress.setOnCancelListener(ignored -> abort());
        dialog = progress;
        progress.show();
    }

    private void failed(long token, String fallback, Exception failure) {
        // Only the reader/writer's bounded, user-facing messages are shown. Provider exceptions can contain paths.
        String message = failure instanceof IOException ? failure.getMessage() : null;
        String safe = message != null && (message.startsWith("Document ") || message.startsWith("Draft ")
                || message.startsWith("A document ") || message.startsWith("A table ") || message.startsWith("A spreadsheet ")
                || message.startsWith("Choose a TXT") || message.startsWith("Word document ") || message.startsWith("Workbook ")
                || message.startsWith("Presentation slides ") || message.startsWith("Another document ")) ? message : fallback;
        post(token, () -> {
            reset();
            toast(safe);
        });
    }

    private void post(long token, Runnable action) {
        activity.runOnUiThread(() -> {
            if (!closed && generation == token && !activity.isFinishing() && !activity.isDestroyed()) action.run();
        });
    }

    private boolean available() {
        if (closed || activity.isFinishing() || activity.isDestroyed()) return false;
        if (step != Step.IDLE) {
            toast("Finish the current document first.");
            return false;
        }
        return true;
    }

    private void abort() {
        generation++;
        if (running != null) running.cancel(true);
        reset();
    }

    private void reset() {
        dismissDialog();
        running = null;
        send = null;
        question = null;
        exportBytes = null;
        step = Step.IDLE;
    }

    private void dismissDialog() {
        if (dialog == null) return;
        AlertDialog shown = dialog;
        dialog = null;
        shown.dismiss();
    }

    void close() {
        if (closed) return;
        closed = true;
        abort();
        worker.shutdownNow();
    }

    private TextView label(String value, int size, int color) {
        TextView text = new TextView(activity);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        return text;
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }

    private static String filename(String title, String extension) {
        String name = title == null ? "" : title.replaceAll("[\\p{Cc}\\p{Cf}\\\\/:*?\"<>|]+", " ").trim();
        if (name.endsWith("." + extension)) name = name.substring(0, name.length() - extension.length() - 1).trim();
        if (name.isEmpty()) name = "Pico document";
        int count = name.codePointCount(0, name.length());
        if (count > 70) name = name.substring(0, name.offsetByCodePoints(0, 70));
        return name + "." + extension;
    }

    private int dp(float value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
}
