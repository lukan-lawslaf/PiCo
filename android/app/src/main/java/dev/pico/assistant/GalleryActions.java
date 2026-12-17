package dev.pico.assistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.BaseColumns;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.MediaStore;
import android.view.PixelCopy;
import android.view.View;
import android.view.WindowManager;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** Runs approved tool calls with access limited to the items chosen in Android. */
final class GalleryActions {
    private static final int ALBUM_PARENT = 7100;
    private static final int PICK_PHOTOS = 7101;
    private static final int REVIEW_MOVE = 7102;
    private static final int REVIEW_TRASH = 7103;
    private static final int SEARCH_FOLDER = 7104;
    private static final int SAVE_SCREENSHOT = 7105;
    private static final int SEARCH_ENTRY_LIMIT = 5000;
    private static final int SEARCH_RESULT_LIMIT = 12;
    private static final String PICTURES = Environment.DIRECTORY_PICTURES;
    private static final String EXTERNAL_STORAGE = "com.android.externalstorage.documents";
    private static final WeakHashMap<MainActivity, Pending> ACTIVE = new WeakHashMap<>();

    private GalleryActions() {}

    // Calls and activity results arrive on the UI thread. A null return starts an asynchronous flow.
    static String run(MainActivity activity, ToolCall call) {
        if (ACTIVE.containsKey(activity)) return "Finish the current gallery or file action first.";
        String album = call.args.optString("album").trim();
        String filter = call.args.optString("filter").trim();
        switch (call.name) {
            case "create_album":
                return createAlbum(activity, call.args.optString("name").trim());
            case "move_photos":
                if (!validAlbum(album)) return "Give the album a valid folder name without slashes.";
                return selectPhotos(activity, album, filter, false);
            case "delete_photos":
                return selectPhotos(activity, "", filter, true);
            case "search_documents":
                return searchDocuments(activity, call.args.optString("query").trim());
            case "take_screenshot":
                return screenshot(activity);
            default:
                return "That gallery action is unavailable.";
        }
    }

    static boolean result(MainActivity activity, int request, int result, Intent data) {
        if (request < ALBUM_PARENT || request > SAVE_SCREENSHOT) return false;
        Pending pending = ACTIVE.get(activity);
        if (pending == null || pending.request != request) {
            if (pending == null && alive(activity)) {
                activity.galleryReply(request == REVIEW_TRASH && result == Activity.RESULT_OK
                        ? "Android finished the approved move to Trash."
                        : "The gallery or file action was interrupted. Ask again to restart it.");
            }
            return true;
        }
        if (result != Activity.RESULT_OK) {
            finish(activity, pending, "Canceled.");
            return true;
        }

        ContentResolver resolver = activity.getContentResolver();
        Uri uri = data == null ? null : data.getData();
        switch (request) {
            case ALBUM_PARENT:
                if (!isPicturesTree(uri)) {
                    finish(activity, pending, "Choose the Pictures folder in internal storage to create a photo album.");
                } else {
                    onWorker(activity, pending, () -> makeAlbum(resolver, uri, pending.detail));
                }
                break;
            case PICK_PHOTOS:
                prepareReview(activity, pending, selectedUris(data));
                break;
            case REVIEW_MOVE:
                onWorker(activity, pending, () -> movePhotos(resolver, pending));
                break;
            case REVIEW_TRASH:
                finish(activity, pending, "Moved " + photos(pending.media.size()) + " to Trash.");
                break;
            case SEARCH_FOLDER:
                if (!isTree(uri)) {
                    finish(activity, pending, "Android did not share a folder to search.");
                } else {
                    onWorker(activity, pending, () -> findDocuments(resolver, uri, pending.detail));
                }
                break;
            case SAVE_SCREENSHOT:
                if (!isContentUri(uri)) {
                    finish(activity, pending, "Android did not provide a location to save the screenshot.");
                } else {
                    onWorker(activity, pending, () -> saveScreenshot(resolver, uri, pending.screenshot));
                }
                break;
            default:
                break;
        }
        return true;
    }

    private static String createAlbum(MainActivity activity, String name) {
        if (!validAlbum(name)) return "Give the album a valid folder name without slashes.";
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                .putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(
                        EXTERNAL_STORAGE, "primary:" + PICTURES));
        return explainAndPick(activity, new Pending(ALBUM_PARENT, name, false), "Create photo album",
                "Choose Pictures in internal storage. Pico will create the folder “" + name + "” there. "
                        + "Some gallery apps show an album only after it contains a photo.", picker);
    }

    private static String selectPhotos(MainActivity activity, String album, String filter, boolean trash) {
        if (Build.VERSION.SDK_INT < 30) {
            return "Moving photos or sending them to Trash requires Android 11 or later.";
        }
        if (filter.isEmpty()) return "Which photos do you want to select?";
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        String action = trash ? "Move photos to Trash" : "Move photos to “" + album + "”";
        String scope = trash ? "Android will review the move to Trash."
                : "Choose photos in internal storage. Android will review access before Pico moves them into Pictures/"
                        + album + ".";
        return explainAndPick(activity, new Pending(PICK_PHOTOS, album, trash), action,
                "Select the photos that match “" + filter + "” yourself. Only your selections can be changed. "
                        + scope, picker);
    }

    private static String searchDocuments(MainActivity activity, String query) {
        if (query.isEmpty()) return "What should I search for in your documents?";
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return explainAndPick(activity, new Pending(SEARCH_FOLDER, query, false), "Search document names",
                "Choose a folder. Pico will look for “" + query + "” in file names in that folder and its subfolders.",
                picker);
    }

    private static String explainAndPick(MainActivity activity, Pending pending, String title,
                                         String explanation, Intent picker) {
        ACTIVE.put(activity, pending);
        try {
            new AlertDialog.Builder(activity)
                    .setTitle(title)
                    .setMessage(explanation)
                    .setNegativeButton("Cancel", (dialog, which) -> finish(activity, pending, "Canceled."))
                    .setPositiveButton("Choose", (dialog, which) -> launchPicker(activity, pending, picker))
                    .setOnCancelListener(dialog -> finish(activity, pending, "Canceled."))
                    .show();
            return null;
        } catch (RuntimeException error) {
            ACTIVE.remove(activity);
            return "Pico couldn’t open the review dialog.";
        }
    }

    private static void launchPicker(MainActivity activity, Pending pending, Intent intent) {
        try {
            activity.startActivityForResult(intent, pending.request);
        } catch (RuntimeException error) {
            finish(activity, pending, "Android couldn’t open the file picker for this action.");
        }
    }

    private static void prepareReview(MainActivity activity, Pending pending, Set<Uri> selected) {
        if (selected.isEmpty()) {
            finish(activity, pending, "No photos selected.");
            return;
        }
        if (selected.size() > 2000) {
            finish(activity, pending, "Select at most 2,000 photos at a time.");
            return;
        }
        ContentResolver resolver = activity.getContentResolver();
        Context context = activity.getApplicationContext();
        StorageTools.WORK.execute(() -> {
            try {
                Set<Uri> media = new LinkedHashSet<>();
                for (Uri uri : selected) {
                    Uri item = localImage(context, resolver, uri, pending.trash);
                    if (item == null) {
                        activity.runOnUiThread(() -> finish(activity, pending, pending.trash
                                ? "Select local photos from Android’s Images category. The selection was left as is."
                                : "Select photos from internal storage. The selection was left as is."));
                        return;
                    }
                    media.add(item);
                }
                PendingIntent review = pending.trash ? MediaStore.createTrashRequest(resolver, media, true)
                        : MediaStore.createWriteRequest(resolver, media);
                activity.runOnUiThread(() -> showMediaReview(activity, pending, media, review));
            } catch (RuntimeException error) {
                activity.runOnUiThread(() -> finish(activity, pending,
                        "Android couldn’t review the selected photos. Try choosing them from the Images category."));
            }
        });
    }

    private static void showMediaReview(MainActivity activity, Pending pending, Set<Uri> media, PendingIntent review) {
        if (!alive(activity) || ACTIVE.get(activity) != pending) return;
        pending.media = media;
        pending.request = pending.trash ? REVIEW_TRASH : REVIEW_MOVE;
        try {
            activity.startIntentSenderForResult(review.getIntentSender(), pending.request, null, 0, 0, 0);
        } catch (IntentSender.SendIntentException | RuntimeException error) {
            finish(activity, pending, "Android couldn’t open its review for the selected photos.");
        }
    }

    private static Uri localImage(Context context, ContentResolver resolver, Uri uri, boolean trash) {
        Uri item = MediaStore.AUTHORITY.equals(uri.getAuthority()) ? uri : MediaStore.getMediaUri(context, uri);
        if (item == null || !MediaStore.AUTHORITY.equals(item.getAuthority())) return null;
        String[] columns = {BaseColumns._ID, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.VOLUME_NAME};
        try (Cursor row = resolver.query(item, columns, null, null, null)) {
            if (row == null || !row.moveToFirst()) return null;
            long id = row.getLong(0);
            String mime = row.getString(1);
            String volume = row.getString(2);
            if (row.moveToNext() || mime == null || !mime.startsWith("image/") || volume == null
                    || (!trash && !MediaStore.VOLUME_EXTERNAL_PRIMARY.equals(volume))) return null;
            // Android's Images picker can return an item on the synthetic "external" volume.
            return ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(volume), id);
        }
    }

    private static String movePhotos(ContentResolver resolver, Pending pending) {
        String path = PICTURES + "/" + pending.detail + "/";
        ContentValues destination = new ContentValues();
        destination.put(MediaStore.MediaColumns.RELATIVE_PATH, path);
        int moved = 0;
        int alreadyThere = 0;
        int unverified = 0;
        for (Uri uri : pending.media) {
            try {
                String source = relativePath(resolver, uri);
                if (source == null) continue;
                if (path.equals(source)) {
                    alreadyThere++;
                } else if (resolver.update(uri, destination, null, null) > 0) {
                    unverified++;
                    if (path.equals(relativePath(resolver, uri))) {
                        unverified--;
                        moved++;
                    }
                }
            } catch (RuntimeException error) {
                // A provider may reject a file. Keep processing the approved selection and report the count.
            }
        }
        int failures = pending.media.size() - moved - alreadyThere - unverified;
        String message = "Moved " + photos(moved) + " into Pictures/" + pending.detail + ".";
        if (alreadyThere > 0) message += " Already there: " + photos(alreadyThere) + ".";
        if (failures > 0) message += " Couldn’t move " + photos(failures) + ".";
        if (unverified > 0) message += " Couldn’t verify the new location for " + photos(unverified) + ".";
        return message;
    }

    private static String relativePath(ContentResolver resolver, Uri uri) {
        try (Cursor row = resolver.query(uri, new String[]{MediaStore.MediaColumns.RELATIVE_PATH},
                null, null, null)) {
            return row != null && row.moveToFirst() ? row.getString(0) : null;
        }
    }

    private static String makeAlbum(ContentResolver resolver, Uri tree, String name) {
        String parentId = DocumentsContract.getTreeDocumentId(tree);
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentId);
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        String[] columns = {Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE};
        try (Cursor rows = resolver.query(children, columns, null, null, null)) {
            if (rows == null) return "Pico couldn’t read the Pictures folder.";
            while (rows.moveToNext()) {
                if (name.equals(rows.getString(0))) {
                    return Document.MIME_TYPE_DIR.equals(rows.getString(1))
                            ? "Pictures/" + name + " already exists."
                            : "A file named “" + name + "” already exists in Pictures.";
                }
            }
            Uri album = DocumentsContract.createDocument(resolver, parent, Document.MIME_TYPE_DIR, name);
            if (album == null) return "Android couldn’t create the album folder.";
            try (Cursor folder = resolver.query(album, columns, null, null, null)) {
                if (folder != null && folder.moveToFirst() && Document.MIME_TYPE_DIR.equals(folder.getString(1))) {
                    String actualName = folder.getString(0);
                    if (actualName != null) return "Created Pictures/" + actualName
                            + ". Your gallery may show it once it contains a photo.";
                }
            }
            return "Android created a folder in Pictures, but Pico couldn’t verify its name.";
        } catch (IOException | RuntimeException error) {
            return "Pico couldn’t complete the album folder request in Pictures.";
        }
    }

    private static String findDocuments(ContentResolver resolver, Uri tree, String query) {
        ArrayDeque<Folder> folders = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        List<String> matches = new ArrayList<>();
        String root = DocumentsContract.getTreeDocumentId(tree);
        folders.add(new Folder(root, ""));
        visited.add(root);
        String needle = query.toLowerCase(Locale.ROOT);
        String[] columns = {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE};
        boolean incomplete = false;
        int inspected = 0;
        while (!folders.isEmpty() && inspected < SEARCH_ENTRY_LIMIT && matches.size() <= SEARCH_RESULT_LIMIT) {
            Folder folder = folders.removeFirst();
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder.id);
            try (Cursor rows = resolver.query(children, columns, null, null, null)) {
                if (rows == null) throw new IllegalStateException("Folder unavailable");
                while (rows.moveToNext() && inspected < SEARCH_ENTRY_LIMIT && matches.size() <= SEARCH_RESULT_LIMIT) {
                    inspected++;
                    String name = rows.getString(1);
                    if (name == null) continue;
                    String path = folder.prefix + name.replace('\n', ' ').replace('\r', ' ');
                    if (Document.MIME_TYPE_DIR.equals(rows.getString(2))) {
                        String id = rows.getString(0);
                        if (id != null && visited.add(id)) folders.addLast(new Folder(id, path + "/"));
                    } else if (name.toLowerCase(Locale.ROOT).contains(needle)) {
                        matches.add(path);
                    }
                }
                incomplete |= rows.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING, false);
            } catch (RuntimeException error) {
                if (root.equals(folder.id)) return "Pico couldn’t read the selected folder.";
                incomplete = true;
            }
        }
        if (matches.isEmpty()) return incomplete || inspected >= SEARCH_ENTRY_LIMIT
                ? "No matching file names in the folders Pico could check. The search was incomplete."
                : "No file names in the selected folder matched “" + query + "”.";
        int shown = Math.min(SEARCH_RESULT_LIMIT, matches.size());
        String message = "Matching files in the selected folder:\n" + String.join("\n", matches.subList(0, shown));
        if (matches.size() > shown) return message + "\nMore matches may be available. Try a more specific search.";
        if (incomplete || inspected >= SEARCH_ENTRY_LIMIT) return message + "\nThe search was incomplete.";
        return message;
    }

    private static String screenshot(MainActivity activity) {
        View view = activity.getWindow().getDecorView();
        if (!view.isAttachedToWindow() || view.getWidth() <= 0 || view.getHeight() <= 0
                || (activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0) {
            return "Pico’s current window can’t be captured.";
        }
        Bitmap image;
        try {
            image = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        } catch (RuntimeException | OutOfMemoryError error) {
            return "Pico couldn’t allocate a screenshot of its window.";
        }
        Pending pending = new Pending(SAVE_SCREENSHOT, "", false);
        pending.screenshot = image;
        ACTIVE.put(activity, pending);
        try {
            PixelCopy.request(activity.getWindow(), image, status -> {
                if (!alive(activity)) {
                    ACTIVE.remove(activity);
                    image.recycle();
                } else if (status != PixelCopy.SUCCESS) {
                    finish(activity, pending, "Android couldn’t capture Pico’s current window.");
                } else {
                    Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("image/png")
                            .putExtra(Intent.EXTRA_TITLE, "Pico-screenshot.png");
                    launchPicker(activity, pending, save);
                }
            }, new Handler(Looper.getMainLooper()));
            return null;
        } catch (RuntimeException error) {
            ACTIVE.remove(activity);
            image.recycle();
            return "Android couldn’t capture Pico’s current window.";
        }
    }

    private static String saveScreenshot(ContentResolver resolver, Uri uri, Bitmap image) {
        try (OutputStream output = resolver.openOutputStream(uri, "wt")) {
            if (output == null || !image.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                return "Pico couldn’t save the screenshot to the selected file.";
            }
        } catch (IOException | RuntimeException error) {
            return "Pico couldn’t save the screenshot to the selected file.";
        }
        return "Saved a screenshot of Pico’s window to the file you selected.";
    }

    private static Set<Uri> selectedUris(Intent data) {
        Set<Uri> selected = new LinkedHashSet<>();
        if (data == null) return selected;
        if (isContentUri(data.getData())) selected.add(data.getData());
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri uri = clip.getItemAt(i).getUri();
                if (isContentUri(uri)) selected.add(uri);
            }
        }
        return selected;
    }

    private static boolean isContentUri(Uri uri) {
        return uri != null && ContentResolver.SCHEME_CONTENT.equals(uri.getScheme());
    }

    private static boolean isTree(Uri uri) {
        return isContentUri(uri) && DocumentsContract.isTreeUri(uri);
    }

    private static boolean isPicturesTree(Uri uri) {
        return isTree(uri) && EXTERNAL_STORAGE.equals(uri.getAuthority())
                && ("primary:" + PICTURES).equals(DocumentsContract.getTreeDocumentId(uri));
    }

    private static boolean validAlbum(String name) {
        return !name.isEmpty() && !name.startsWith(".") && !name.matches(".*[\\\\/:*?\"<>|\\p{Cntrl}].*");
    }

    private static String photos(int count) {
        return count + (count == 1 ? " photo" : " photos");
    }

    private static boolean alive(MainActivity activity) {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    private static void onWorker(MainActivity activity, Pending pending, Supplier<String> operation) {
        StorageTools.WORK.execute(() -> {
            String message;
            try {
                message = operation.get();
            } catch (RuntimeException error) {
                message = "Pico couldn’t complete the gallery or file action.";
            }
            String reply = message;
            activity.runOnUiThread(() -> finish(activity, pending, reply));
        });
    }

    private static void finish(MainActivity activity, Pending pending, String reply) {
        if (ACTIVE.get(activity) != pending) return;
        ACTIVE.remove(activity);
        if (pending.screenshot != null) pending.screenshot.recycle();
        if (alive(activity)) activity.galleryReply(reply);
    }

    private static final class Pending {
        int request;
        final String detail;
        final boolean trash;
        Set<Uri> media;
        Bitmap screenshot;

        Pending(int request, String detail, boolean trash) {
            this.request = request;
            this.detail = detail;
            this.trash = trash;
        }
    }

    private static final class Folder {
        final String id;
        final String prefix;

        Folder(String id, String prefix) {
            this.id = id;
            this.prefix = prefix;
        }
    }

}
