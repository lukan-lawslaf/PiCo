package dev.pico.assistant;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Private conversations. Stores display text and the caller's provider-bound text snapshot. */
final class ChatLibrary extends SQLiteOpenHelper {
    static final int LIST_LIMIT = 60;
    static final int TITLE_LIMIT = 80;
    static final int PROJECT_LIMIT = 48;
    private static final int MESSAGE_LIMIT = 60;
    private static final int HISTORY_LIMIT = 100000;
    private static final int CONTEXT_LIMIT = 512000;

    ChatLibrary(Context context) {
        this(context, "pico-chats.db");
    }

    // A separate database name allows instrumentation to exercise deletion without touching real chats.
    ChatLibrary(Context context, String databaseName) {
        super(context.getApplicationContext(), databaseName, null, 1);
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
        try (Cursor setting = db.rawQuery("PRAGMA secure_delete=ON", null)) {
            setting.moveToFirst();
        }
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE chats (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "title TEXT NOT NULL, title_search TEXT NOT NULL, project TEXT NOT NULL DEFAULT '', " +
                "project_search TEXT NOT NULL DEFAULT '', pinned INTEGER NOT NULL DEFAULT 0, " +
                "updated_at INTEGER NOT NULL, preview TEXT NOT NULL, " +
                "base TEXT NOT NULL, model TEXT NOT NULL, context_json TEXT NOT NULL)");
        db.execSQL("CREATE INDEX chats_recent ON chats(pinned DESC, updated_at DESC, id DESC)");
        db.execSQL("CREATE TABLE messages (chat_id INTEGER NOT NULL, position INTEGER NOT NULL, " +
                "body TEXT NOT NULL, body_search TEXT NOT NULL, source TEXT NOT NULL, " +
                "PRIMARY KEY(chat_id, position), FOREIGN KEY(chat_id) REFERENCES chats(id) ON DELETE CASCADE)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Missing chat library migration from version " + oldVersion
                + " to " + newVersion);
    }

    long save(long id, List<String> history, List<String> sources, String base, String model,
              String contextJson) {
        if (history == null || sources == null || history.size() != sources.size()
                || history.size() > MESSAGE_LIMIT || id < 0) {
            throw new IllegalArgumentException("Invalid chat snapshot");
        }
        int length = 0;
        String title = "New chat";
        boolean foundTitle = false;
        for (int i = 0; i < history.size(); i++) {
            String message = history.get(i);
            if (message == null || message.isEmpty() || (message.charAt(0) != 'U' && message.charAt(0) != 'P')
                    || message.length() > HISTORY_LIMIT - length || value(sources.get(i)).length() > 1000) {
                throw new IllegalArgumentException("Invalid chat message");
            }
            length += message.length();
            if (!foundTitle && message.charAt(0) == 'U') {
                String candidate = compact(message.substring(1));
                if (!candidate.isEmpty()) {
                    title = shorten(candidate, TITLE_LIMIT);
                    foundTitle = true;
                }
            }
        }

        base = value(base);
        model = value(model);
        contextJson = value(contextJson);
        if (base.length() > 512 || model.length() > 180 || contextJson.length() > CONTEXT_LIMIT) {
            throw new IllegalArgumentException("Chat provider context is too large");
        }

        ContentValues chat = new ContentValues();
        chat.put("updated_at", System.currentTimeMillis());
        chat.put("preview", preview(history));
        chat.put("base", base);
        chat.put("model", model);
        chat.put("context_json", contextJson);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (id == 0) {
                chat.put("title", title);
                chat.put("title_search", searchable(title));
                id = db.insertOrThrow("chats", null, chat);
            } else {
                if (db.update("chats", chat, "id=?", idArgs(id)) != 1) {
                    throw new IllegalArgumentException("Chat no longer exists");
                }
                db.delete("messages", "chat_id=?", idArgs(id));
            }
            for (int position = 0; position < history.size(); position++) {
                String message = history.get(position);
                ContentValues row = new ContentValues();
                row.put("chat_id", id);
                row.put("position", position);
                row.put("body", message);
                row.put("body_search", searchable(message.substring(1)));
                row.put("source", value(sources.get(position)));
                db.insertOrThrow("messages", null, row);
            }
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    Entry get(long id) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor chat = db.query("chats", new String[]{"base", "model", "context_json"},
                "id=?", idArgs(id), null, null, null)) {
            if (!chat.moveToFirst()) return null;
            Entry entry = new Entry(id, chat.getString(0), chat.getString(1), chat.getString(2));
            try (Cursor rows = db.query("messages", new String[]{"body", "source"}, "chat_id=?",
                    idArgs(id), null, null, "position ASC")) {
                while (rows.moveToNext()) {
                    entry.history.add(rows.getString(0));
                    entry.sources.add(rows.getString(1));
                }
            }
            return entry;
        }
    }

    /** Null project selects all projects. Empty project selects unfiled chats. */
    List<Summary> list(String search, String project) {
        String term = searchable(value(search));
        StringBuilder selection = new StringBuilder("1");
        List<String> args = new ArrayList<>();
        if (!term.isEmpty()) {
            selection.append(" AND (instr(c.title_search, ?) > 0 OR instr(c.project_search, ?) > 0 " +
                    "OR EXISTS (SELECT 1 FROM messages m WHERE m.chat_id=c.id AND instr(m.body_search, ?) > 0))");
            args.add(term);
            args.add(term);
            args.add(term);
        }
        if (project != null) {
            selection.append(" AND c.project=?");
            args.add(project);
        }
        ArrayList<Summary> result = new ArrayList<>();
        String sql = "SELECT c.id, c.title, c.project, c.pinned, c.updated_at, c.preview " +
                "FROM chats c WHERE " + selection + " ORDER BY c.pinned DESC, c.updated_at DESC, c.id DESC LIMIT " + LIST_LIMIT;
        try (Cursor rows = getReadableDatabase().rawQuery(sql, args.toArray(new String[0]))) {
            while (rows.moveToNext()) {
                result.add(new Summary(rows.getLong(0), rows.getString(1), rows.getString(2),
                        rows.getInt(3) != 0, rows.getLong(4), rows.getString(5)));
            }
        }
        return result;
    }

    List<String> projects() {
        ArrayList<String> projects = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT DISTINCT project FROM chats " +
                "WHERE project<>'' ORDER BY project COLLATE NOCASE LIMIT " + LIST_LIMIT, null)) {
            while (rows.moveToNext()) projects.add(rows.getString(0));
        }
        return projects;
    }

    boolean hasChats() {
        try (Cursor row = getReadableDatabase().rawQuery("SELECT 1 FROM chats LIMIT 1", null)) {
            return row.moveToFirst();
        }
    }

    void rename(long id, String title) {
        String label = shorten(compact(value(title)), TITLE_LIMIT);
        if (label.isEmpty()) throw new IllegalArgumentException("Enter a chat name");
        ContentValues values = new ContentValues();
        values.put("title", label);
        values.put("title_search", searchable(label));
        getWritableDatabase().update("chats", values, "id=?", idArgs(id));
    }

    void setProject(long id, String project) {
        String label = shorten(compact(value(project)), PROJECT_LIMIT);
        ContentValues values = new ContentValues();
        values.put("project", label);
        values.put("project_search", searchable(label));
        getWritableDatabase().update("chats", values, "id=?", idArgs(id));
    }

    void pin(long id, boolean pinned) {
        ContentValues values = new ContentValues();
        values.put("pinned", pinned ? 1 : 0);
        getWritableDatabase().update("chats", values, "id=?", idArgs(id));
    }

    void delete(long id) {
        getWritableDatabase().delete("chats", "id=?", idArgs(id));
    }

    void clearAll() {
        getWritableDatabase().delete("chats", null, null);
    }

    private static String[] idArgs(long id) {
        return new String[]{Long.toString(id)};
    }

    private static String value(String text) {
        return text == null ? "" : text;
    }

    private static String compact(String text) {
        return text.replaceAll("[\\s\\p{Z}]+", " ").trim();
    }

    private static String searchable(String text) {
        return compact(Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT));
    }

    private static String shorten(String value, int max) {
        if (value.codePointCount(0, value.length()) <= max) return value;
        return value.substring(0, value.offsetByCodePoints(0, max));
    }

    private static String preview(List<String> history) {
        for (int i = history.size() - 1; i >= 0; i--) {
            String text = compact(history.get(i).substring(1));
            if (!text.isEmpty()) return shorten(text, 160);
        }
        return "";
    }

    static final class Entry {
        final long id;
        final ArrayList<String> history = new ArrayList<>();
        final ArrayList<String> sources = new ArrayList<>();
        final String base, model, contextJson;

        Entry(long id, String base, String model, String contextJson) {
            this.id = id;
            this.base = base;
            this.model = model;
            this.contextJson = contextJson;
        }
    }

    static final class Summary {
        final long id, updatedAt;
        final String title, project, preview;
        final boolean pinned;

        Summary(long id, String title, String project, boolean pinned, long updatedAt, String preview) {
            this.id = id;
            this.title = title;
            this.project = project;
            this.pinned = pinned;
            this.updatedAt = updatedAt;
            this.preview = preview;
        }
    }
}
