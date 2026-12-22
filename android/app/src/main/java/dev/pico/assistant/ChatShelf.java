package dev.pico.assistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Local chat browsing and organization. The activity owns active model and conversation state. */
final class ChatShelf {
    interface Listener {
        void open(ChatLibrary.Entry entry);
        void newChat();
        void deleted(long id);
    }

    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private final Activity activity;
    private final ChatLibrary db;
    private final Listener listener;
    private final Dialog dialog;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable render = this::refresh;
    private long currentId;
    private String project;
    private EditText search;
    private TextView projects, clear, listTitle;
    private LinearLayout rows;
    private ScrollView scroll;

    static Dialog show(Activity activity, ChatLibrary db, long currentId, Listener listener) {
        if (activity.isFinishing()) return null;
        ChatShelf shelf = new ChatShelf(activity, db, currentId, listener);
        shelf.show();
        return shelf.dialog;
    }

    private ChatShelf(Activity activity, ChatLibrary db, long currentId, Listener listener) {
        this.activity = activity;
        this.db = db;
        this.currentId = currentId;
        this.listener = listener;
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
    }

    private void show() {
        LinearLayout panel = column();
        panel.setPadding(dp(20), 0, dp(20), dp(12));
        panel.setBackground(Panels.rounded(activity, Panels.BG, 30));
        panel.setClipToOutline(true);
        panel.setFocusableInTouchMode(true);
        panel.addView(Panels.handle(activity), MATCH, dp(20));

        LinearLayout header = row();
        TextView heading = label("Chats", 27, Panels.TEXT, true);
        heading.setLetterSpacing(-.028f);
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        header.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1));
        View create = new Art.Icon(activity, "compose", Panels.ACCENT, 23);
        Panels.press(create, Color.TRANSPARENT, 24, "New chat", () -> {
            dismiss();
            listener.newChat();
        });
        header.addView(create, dp(48), dp(48));
        View close = Panels.close(activity, this::dismiss);
        close.setContentDescription("Close chats");
        header.addView(close, dp(48), dp(48));
        panel.addView(header, MATCH, WRAP);
        space(panel, 12);

        search = input("Search chats or messages", "", 160);
        search.setBackgroundColor(Color.TRANSPARENT);
        search.setPadding(0, dp(8), dp(12), dp(8));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        LinearLayout searchBar = row();
        searchBar.setBackground(Panels.rounded(activity, Panels.CARD, 14));
        searchBar.addView(new Art.Icon(activity, "search", Panels.SUB, 20), dp(44), dp(48));
        searchBar.addView(search, new LinearLayout.LayoutParams(0, WRAP, 1));
        searchBar.setMinimumHeight(dp(50));
        search.setOnFocusChangeListener((v, focused) -> {
            GradientDrawable background = Panels.rounded(activity, Panels.CARD, 14);
            if (focused) background.setStroke(dp(1), Panels.ACCENT);
            searchBar.setBackground(background);
        });
        panel.addView(searchBar, MATCH, WRAP);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                handler.removeCallbacks(render);
                handler.postDelayed(render, 160);
            }
            @Override public void afterTextChanged(Editable editable) { }
        });
        search.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            hideKeyboard();
            handler.removeCallbacks(render);
            refresh();
            return true;
        });
        space(panel, 4);

        scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        LinearLayout content = column();
        LinearLayout filters = row();
        listTitle = label("Conversations", 14, Panels.SUB, true);
        filters.addView(listTitle, new LinearLayout.LayoutParams(0, WRAP, 1));
        projects = button("All projects  ▾", Color.TRANSPARENT, Panels.ACCENT, this::chooseProjectFilter);
        projects.setTextSize(14);
        projects.setSingleLine(true);
        projects.setEllipsize(TextUtils.TruncateAt.END);
        projects.setMaxWidth(dp(164));
        filters.addView(projects, WRAP, WRAP);
        content.addView(filters, MATCH, WRAP);
        rows = column();
        rows.setBackground(Panels.rounded(activity, Panels.CARD, 18));
        rows.setClipToOutline(true);
        content.addView(rows, MATCH, WRAP);
        space(content, 12);
        clear = button("Clear saved chats", Color.TRANSPARENT, Panels.DANGER, this::confirmClear);
        clear.setTextSize(14);
        content.addView(clear, MATCH, WRAP);
        scroll.addView(content, MATCH, WRAP);
        panel.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));

        dialog.setContentView(panel);
        panel.requestFocus();
        dialog.setOnDismissListener(ignored -> handler.removeCallbacks(render));
        Window window = dialog.getWindow();
        View decor = activity.getWindow().getDecorView();
        int height = decor.getHeight() > 0 ? decor.getHeight() : activity.getResources().getDisplayMetrics().heightPixels;
        Panels.show(dialog, activity, Math.min(dp(850), Math.round(height * .90f)));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        panel.requestFocus();
        refresh();
    }

    private void refresh() {
        if (!dialog.isShowing()) return;
        rows.removeAllViews();
        String query = search.getText().toString().trim();
        String projectName = project == null ? "All projects" : project.isEmpty() ? "Unfiled" : project;
        projects.setText(projectName + "  ▾");
        projects.setContentDescription("Filter by project: " + projectName);
        listTitle.setText(query.isEmpty() ? "Conversations" : "Search results");
        try {
            List<ChatLibrary.Summary> items = db.list(query, project);
            if (items.isEmpty()) {
                String title = query.isEmpty() ? project == null ? "No saved chats yet" : "No chats here" : "No matching chats";
                String detail = query.isEmpty() && project == null ? "Start a conversation. Saved chats appear here." : "Try different search words or choose another project.";
                empty(title, detail);
            } else {
                for (int i = 0; i < items.size(); i++) {
                    if (i > 0) Panels.divider(rows, 16);
                    addChat(items.get(i));
                }
                if (items.size() == ChatLibrary.LIST_LIMIT) {
                    Panels.divider(rows, 16);
                    TextView limit = label("Search to find older conversations.", 13, Panels.SUB, false);
                    limit.setPadding(dp(16), dp(12), dp(16), dp(12));
                    rows.addView(limit, MATCH, WRAP);
                }
            }
            clear.setVisibility(db.hasChats() ? View.VISIBLE : View.GONE);
        } catch (RuntimeException failure) {
            empty("Couldn’t load chats", "Close and reopen your chat library to retry.");
            clear.setVisibility(View.GONE);
        }
        scroll.scrollTo(0, 0);
    }

    private void empty(String title, String detail) {
        LinearLayout state = column();
        state.setGravity(Gravity.CENTER);
        state.setPadding(dp(17), dp(32), dp(17), dp(32));
        state.addView(new Art.Icon(activity, "shelf", Panels.SUB, 30), dp(48), dp(48));
        space(state, 12);
        TextView heading = label(title, 19, Panels.TEXT, true);
        heading.setGravity(Gravity.CENTER);
        state.addView(heading, MATCH, WRAP);
        space(state, 8);
        TextView message = label(detail, 15, Panels.SUB, false);
        message.setGravity(Gravity.CENTER);
        state.addView(message, MATCH, WRAP);
        rows.addView(state, MATCH, WRAP);
    }

    private void addChat(ChatLibrary.Summary summary) {
        boolean current = summary.id == currentId;
        LinearLayout card = row();
        card.setPadding(0, 0, dp(4), 0);

        LinearLayout body = column();
        body.setGravity(Gravity.CENTER_VERTICAL);
        body.setMinimumHeight(dp(72));
        TextView title = label(summary.title, 16, Panels.TEXT, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        body.addView(title, MATCH, WRAP);

        String snippet = previewText(summary.preview);
        if (!snippet.isEmpty()) {
            TextView preview = label(snippet, 14, Panels.SUB, false);
            preview.setMaxLines(2);
            preview.setEllipsize(TextUtils.TruncateAt.END);
            space(body, 3);
            body.addView(preview, MATCH, WRAP);
        }

        String meta = (summary.pinned ? "Pinned  ·  " : "") +
                (summary.project.isEmpty() ? "" : summary.project + "  ·  ") +
                (current ? "Current chat" : System.currentTimeMillis()-summary.updatedAt<60000 ? "Just now" : DateUtils.getRelativeTimeSpanString(summary.updatedAt,
                        System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE));
        TextView subtitle = label(meta, 13, current ? Panels.ACCENT : Panels.SUB, false);
        subtitle.setMaxLines(1);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        space(body, 4);
        body.addView(subtitle, MATCH, WRAP);
        body.setPadding(dp(16), dp(12), dp(4), dp(12));
        Panels.press(body, Color.TRANSPARENT, 12, summary.title + ". " + meta + ". " + snippet,
                () -> open(summary.id));
        card.addView(body, new LinearLayout.LayoutParams(0, WRAP, 1));

        TextView options = label("⋯", 23, Panels.SUB, true);
        options.setGravity(Gravity.CENTER);
        Panels.press(options, Color.TRANSPARENT, 24, "Options for " + summary.title,
                () -> chatMenu(options, summary));
        card.addView(options, dp(48), dp(48));
        rows.addView(card, MATCH, WRAP);
    }

    // The library stores ordinary message text. Compact snippets suppress common Markdown markers.
    private static String previewText(String snippet) {
        return snippet.replaceAll("!?\\[([^\\]]+)\\]\\([^)]*\\)", "$1")
                .replaceAll("(^|\\s)#{1,6}\\s+", "$1")
                .replaceAll("(^|\\s)[*-]\\s+", "$1• ")
                .replaceAll("__(.+?)__", "$1")
                .replaceAll("(?<!\\*)\\*([^*]+)\\*(?!\\*)", "$1")
                .replace("**", "").replace("`", "").trim();
    }

    private void open(long id) {
        ChatLibrary.Entry entry;
        try {
            entry = db.get(id);
        } catch (RuntimeException failure) {
            toast("Couldn’t open this chat.");
            return;
        }
        if (entry == null) {
            refresh();
            return;
        }
        dismiss();
        listener.open(entry);
    }

    private void chatMenu(View anchor, ChatLibrary.Summary summary) {
        PopupMenu menu = new PopupMenu(activity, anchor);
        menu.getMenu().add(0, 1, 0, summary.pinned ? "Unpin" : "Pin chat");
        menu.getMenu().add(0, 2, 1, "Rename");
        menu.getMenu().add(0, 3, 2, "Move to project");
        menu.getMenu().add(0, 4, 3, "Delete chat");
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: update(() -> db.pin(summary.id, !summary.pinned)); break;
                case 2: editName("Rename chat", "Chat name", summary.title, ChatLibrary.TITLE_LIMIT,
                        name -> db.rename(summary.id, name)); break;
                case 3: chooseProject(summary); break;
                case 4: confirmDelete(summary); break;
                default: return false;
            }
            return true;
        });
        menu.show();
    }

    private void chooseProjectFilter() {
        List<String> choices = new ArrayList<>();
        try {
            choices.addAll(db.projects());
        } catch (RuntimeException failure) {
            toast("Couldn’t load projects.");
            return;
        }
        choices.add(0, "Unfiled");
        choices.add(0, "All projects");
        int checked = 0;
        if (project != null) {
            int index = choices.subList(2, choices.size()).indexOf(project);
            checked = project.isEmpty() ? 1 : index < 0 ? -1 : index + 2;
        }
        new AlertDialog.Builder(activity).setTitle("Choose a project")
                .setSingleChoiceItems(choices.toArray(new String[0]), checked, (alert, which) -> {
                    project = which == 0 ? null : which == 1 ? "" : choices.get(which);
                    alert.dismiss();
                    refresh();
                }).setNegativeButton("Cancel", null).show();
    }

    private void chooseProject(ChatLibrary.Summary summary) {
        List<String> choices;
        try {
            choices = new ArrayList<>(db.projects());
        } catch (RuntimeException failure) {
            toast("Couldn’t load projects.");
            return;
        }
        choices.add(0, "Unfiled");
        choices.add(1, "+ Create project");
        new AlertDialog.Builder(activity).setTitle("Move to project")
                .setItems(choices.toArray(new String[0]), (alert, which) -> {
                    if (which == 1) editName("Create project", "Project name", "", ChatLibrary.PROJECT_LIMIT,
                            name -> db.setProject(summary.id, name));
                    else update(() -> db.setProject(summary.id, which == 0 ? "" : choices.get(which)));
                }).setNegativeButton("Cancel", null).show();
    }

    private void editName(String title, String hint, String initial, int limit, Consumer<String> onSave) {
        LinearLayout content = column();
        content.setPadding(dp(22), dp(12), dp(22), 0);
        EditText field = input(hint, initial, limit);
        field.setSelectAllOnFocus(true);
        content.addView(field, MATCH, WRAP);
        AlertDialog editor = new AlertDialog.Builder(activity).setTitle(title).setView(content)
                .setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        editor.setOnShowListener(ignored -> {
            editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String value = field.getText().toString().trim();
                if (value.isEmpty()) {
                    field.setError(hint);
                    return;
                }
                if (update(() -> onSave.accept(value))) editor.dismiss();
            });
            field.requestFocus();
        });
        editor.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        editor.show();
    }

    private void confirmDelete(ChatLibrary.Summary summary) {
        AlertDialog confirmation = new AlertDialog.Builder(activity).setTitle("Delete this chat?")
                .setMessage("“" + summary.title + "” and its saved messages will be removed from Pico.")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (alert, which) -> {
                    try {
                        db.delete(summary.id);
                    } catch (RuntimeException failure) {
                        toast("Couldn’t delete this chat.");
                        return;
                    }
                    if (currentId == summary.id) currentId = 0;
                    refresh();
                    listener.deleted(summary.id);
                }).show();
        confirmation.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Panels.DANGER);
    }

    private void confirmClear() {
        AlertDialog confirmation = new AlertDialog.Builder(activity).setTitle("Clear all saved chats?")
                .setMessage("All saved conversations and projects will be removed from this device.")
                .setNegativeButton("Cancel", null).setPositiveButton("Clear all", (alert, which) -> {
                    try {
                        db.clearAll();
                    } catch (RuntimeException failure) {
                        toast("Couldn’t clear saved chats.");
                        return;
                    }
                    currentId = 0;
                    project = null;
                    search.setText("");
                    handler.removeCallbacks(render);
                    refresh();
                    listener.deleted(0);
                }).show();
        confirmation.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Panels.DANGER);
    }

    private boolean update(Runnable action) {
        try {
            action.run();
            refresh();
            return true;
        } catch (RuntimeException failure) {
            toast("Couldn’t update this chat.");
            return false;
        }
    }

    private void dismiss() {
        hideKeyboard();
        dialog.dismiss();
    }

    private void hideKeyboard() {
        InputMethodManager manager = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) manager.hideSoftInputFromWindow(search.getWindowToken(), 0);
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }

    private EditText input(String hint, String initial, int limit) {
        EditText field = new EditText(activity);
        field.setTextColor(Panels.TEXT);
        field.setHintTextColor(Panels.SUB);
        field.setTextSize(16);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setContentDescription(hint);
        field.setMinHeight(dp(48));
        field.setPadding(dp(14), dp(10), dp(14), dp(10));
        field.setBackground(Panels.rounded(activity, Panels.CARD, 14));
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        field.setText(initial);
        return field;
    }

    private TextView button(String caption, int fill, int text, Runnable action) {
        TextView button = label(caption, 14, text, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), dp(8), dp(10), dp(8));
        button.setMinHeight(dp(48));
        Panels.press(button, fill, 14, caption, action);
        return button;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        return Panels.label(activity, text, size, color, bold);
    }

    private LinearLayout column() {
        return Panels.box(activity, false);
    }

    private LinearLayout row() {
        return Panels.box(activity, true);
    }

    private void space(LinearLayout parent, int amount) {
        parent.addView(new View(activity), MATCH, dp(amount));
    }

    private int dp(int value) {
        return Panels.dp(activity, value);
    }
}
