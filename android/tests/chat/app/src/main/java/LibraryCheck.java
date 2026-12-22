package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static dev.pico.assistant.check.RouteCheck.field;
import static dev.pico.assistant.check.RouteCheck.method;

/** Synthetic database, independent of the user's actual saved conversations. */
final class LibraryCheck {
    static void run(Instrumentation instrumentation, Bundle out) throws Exception {
        Context context = instrumentation.getTargetContext();
        Class<?> type = context.getClassLoader().loadClass("dev.pico.assistant.ChatLibrary");
        Constructor<?> constructor = type.getDeclaredConstructor(Context.class, String.class);
        constructor.setAccessible(true);
        Method save = method(type, "save", long.class, List.class, List.class, String.class, String.class, String.class);
        Method get = method(type, "get", long.class);
        Method list = method(type, "list", String.class, String.class);
        Method rename = method(type, "rename", long.class, String.class);
        Method project = method(type, "setProject", long.class, String.class);
        Method pin = method(type, "pin", long.class, boolean.class);
        Method delete = method(type, "delete", long.class);
        Method clear = method(type, "clearAll");
        Method close = type.getMethod("close");

        String name = "pico-library-check-" + UUID.randomUUID() + ".db";
        Object library = constructor.newInstance(context, name);
        try {
            List<String> firstMessages = Arrays.asList("UFirst chat", "PÜber café 50%", "ULater question", "PFinal reply");
            List<String> firstSources = Arrays.asList("", "Model A", "", "Model A");
            String base = "https://example.invalid/v1";
            String model = "test-a";
            String snapshot = "[{\"role\":\"user\",\"content\":\"test\"}]";
            long first = (Long) save.invoke(library, 0L, firstMessages, firstSources, base, model, snapshot);
            long second = (Long) save.invoke(library, 0L, Arrays.asList("USecond chat", "PSomething else"),
                    Arrays.asList("", "Local"), "", "", "");
            expect(first > 0 && second > first, "Chat IDs not unique");
            expect(summaries(list, library, "über CAFÉ 50%", null).size() == 1, "Message search lost earlier Unicode text");
            expect(summaries(list, library, "100%", null).isEmpty(), "Search treated percent as a wildcard");

            rename.invoke(library, first, "Renamed conversation");
            project.invoke(library, first, "School");
            pin.invoke(library, first, true);
            expect((Long) field(summaries(list, library, "", null).get(0), "id") == first, "Pin order");
            expect(summaries(list, library, "renamed", "School").size() == 1 &&
                    summaries(list, library, "", "").size() == 1, "Rename or project filtering failed");

            List<String> updatedMessages = Arrays.asList("UFirst chat", "PUpdated reply");
            List<String> updatedSources = Arrays.asList("", "Model A");
            expect((Long) save.invoke(library, first, updatedMessages, updatedSources, base, model, snapshot) == first,
                    "Update changed chat ID");
            Object summary = summaries(list, library, "", "School").get(0);
            expect("Renamed conversation".equals(field(summary, "title")) && (Boolean) field(summary, "pinned"),
                    "Save lost organization metadata");
            expect(summaries(list, library, "café", null).isEmpty(), "Previous snapshot remained searchable");

            close.invoke(library);
            library = constructor.newInstance(context, name);
            Object reopened = get.invoke(library, first);
            expect(updatedMessages.equals(field(reopened, "history")) && updatedSources.equals(field(reopened, "sources")) &&
                    base.equals(field(reopened, "base")) && model.equals(field(reopened, "model")) &&
                    snapshot.equals(field(reopened, "contextJson")), "Durable snapshot mismatch");

            delete.invoke(library, first);
            expect(get.invoke(library, first) == null && summaries(list, library, "Updated reply", null).isEmpty(),
                    "Deleted message remained accessible");
            try {
                save.invoke(library, first, updatedMessages, updatedSources, base, model, snapshot);
                throw new AssertionError("Stale ID recreated a deleted chat");
            } catch (InvocationTargetException expected) {
                expect(expected.getCause() instanceof IllegalArgumentException, "Wrong stale ID error");
            }
            expect(get.invoke(library, second) != null, "Delete removed a different conversation");
            clear.invoke(library);
            expect(get.invoke(library, second) == null && summaries(list, library, "", null).isEmpty(),
                    "Clear did not remove all saved chats");
            out.putString("library", "Round-trip, Unicode message search, metadata, reopen and scoped deletion passed");
        } finally {
            close.invoke(library);
            context.deleteDatabase(name);
        }
    }

    private static List<?> summaries(Method list, Object library, String search, String project) throws Exception {
        return (List<?>) list.invoke(library, search, project);
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
