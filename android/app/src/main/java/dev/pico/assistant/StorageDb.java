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

final class StorageDb extends SQLiteOpenHelper {
    static final int NOTE = 1;
    static final int MEMORY = 2;
    static final int MATCH_LIMIT = 5;
    private static StorageDb instance;

    static synchronized StorageDb get(Context context) {
        if (instance == null) instance = new StorageDb(context.getApplicationContext());
        return instance;
    }

    private StorageDb(Context context) {
        super(context, "pico-local.db", null, 1);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "kind INTEGER NOT NULL, text TEXT NOT NULL, search_text TEXT NOT NULL)");
        db.execSQL("CREATE INDEX entries_kind ON entries(kind, id)");
        db.execSQL("CREATE TABLE reminders (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "text TEXT NOT NULL, due_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX reminders_due ON reminders(due_at, id)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Missing local storage migration from version " + oldVersion
                + " to " + newVersion);
    }

    void addEntry(int kind, String text) {
        ContentValues values = new ContentValues();
        values.put("kind", kind);
        values.put("text", text);
        values.put("search_text", searchable(text));
        getWritableDatabase().insertOrThrow("entries", null, values);
    }

    List<Entry> findEntries(int kind, String query, boolean exact) {
        String match = exact ? "search_text = ?" : "instr(search_text, ?) > 0";
        List<Entry> entries = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().query("entries", new String[]{"id", "text"},
                "kind = ? AND " + match, new String[]{Integer.toString(kind), searchable(query)},
                null, null, "id DESC", Integer.toString(MATCH_LIMIT + 1))) {
            while (rows.moveToNext()) entries.add(new Entry(rows.getLong(0), rows.getString(1)));
        }
        return entries;
    }

    /** Rank saved facts by overlap with the current request. Never read notes or contacts. */
    List<String> relevantMemory(String request) {
        java.util.Set<String> terms=new java.util.LinkedHashSet<>();
        for (String token:searchable(request).split("[^\\p{L}\\p{N}]+")) {
            if (token.length()>=4) terms.add(token);
            if (terms.size()==12) break;
        }
        List<String> facts=new ArrayList<>();
        if (terms.isEmpty()) return facts;
        String score=String.join("+",java.util.Collections.nCopies(terms.size(),
                "(instr(' ' || search_text || ' ', ' ' || ? || ' ')>0)"));
        String sql="SELECT text, "+score+" AS relevance FROM entries WHERE kind="+MEMORY+
                " AND relevance>0 ORDER BY relevance DESC,id DESC LIMIT 2";
        try (Cursor rows=getReadableDatabase().rawQuery(sql,terms.toArray(new String[0]))) {
            while (rows.moveToNext()) {
                String fact=rows.getString(0);
                if (fact.length()<=280) facts.add(fact);
            }
        }
        return facts;
    }

    boolean deleteMemory(long id) {
        return getWritableDatabase().delete("entries", "id = ? AND kind = ?",
                new String[]{Long.toString(id), Integer.toString(MEMORY)}) == 1;
    }

    long addReminder(String text, long dueAt) {
        ContentValues values = new ContentValues();
        values.put("text", text);
        values.put("due_at", dueAt);
        return getWritableDatabase().insertOrThrow("reminders", null, values);
    }

    void deleteReminder(long id) {
        getWritableDatabase().delete("reminders", "id = ?", new String[]{Long.toString(id)});
    }

    long nextReminder(long after) {
        try (Cursor rows = getReadableDatabase().query("reminders", new String[]{"due_at"},
                "due_at > ?", new String[]{Long.toString(after)}, null, null, "due_at, id", "1")) {
            return rows.moveToFirst() ? rows.getLong(0) : 0;
        }
    }

    List<Entry> dueReminders(long now) {
        List<Entry> due = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().query("reminders", new String[]{"id", "text"},
                "due_at <= ?", new String[]{Long.toString(now)}, null, null, "due_at, id")) {
            while (rows.moveToNext()) due.add(new Entry(rows.getLong(0), rows.getString(1)));
        }
        return due;
    }

    private static String searchable(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\p{Z}]+", " ").trim();
    }

    static final class Entry {
        final long id;
        final String text;

        Entry(long id, String text) {
            this.id = id;
            this.text = text;
        }
    }
}
