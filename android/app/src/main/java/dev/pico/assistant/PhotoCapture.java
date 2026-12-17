package dev.pico.assistant;

import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shares a single private cache file with the camera activity for each capture. */
public final class PhotoCapture extends ContentProvider {
    private static final String AUTHORITY = "dev.pico.assistant.capture";
    private static final String DIRECTORY = "photo-captures";
    private static final String PATH = "/capture/";
    private static final Pattern CAPTURE_PATH = Pattern.compile(
            PATH + "([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.jpg)");
    private static final int GRANT_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

    static Uri create(Context context) throws IOException {
        File directory = new File(context.getCacheDir(), DIRECTORY);
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Could not create the photo capture directory");
        }
        String name = UUID.randomUUID() + ".jpg";
        if (!new File(directory, name).createNewFile()) {
            throw new IOException("Could not reserve a photo capture file");
        }
        return Uri.parse(ContentResolver.SCHEME_CONTENT + "://" + AUTHORITY + PATH + name);
    }

    static Intent intent(Uri output) {
        Intent capture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(MediaStore.EXTRA_OUTPUT, output)
                .addFlags(GRANT_FLAGS);
        capture.setClipData(ClipData.newRawUri("Capture output", output));
        return capture;
    }

    static void discard(Context context, Uri output) {
        File file = captureFile(context, output);
        if (file != null) {
            context.revokeUriPermission(output, GRANT_FLAGS);
            file.delete();
        }
    }

    private static File captureFile(Context context, Uri uri) {
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())
                || !AUTHORITY.equals(uri.getEncodedAuthority()) || uri.getEncodedPath() == null
                || uri.getEncodedQuery() != null || uri.getEncodedFragment() != null) {
            return null;
        }
        Matcher path = CAPTURE_PATH.matcher(uri.getEncodedPath());
        if (!path.matches()) return null;
        return new File(new File(context.getCacheDir(), DIRECTORY), path.group(1));
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return captureFile(getContext(), uri) == null ? null : "image/jpeg";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File file = captureFile(getContext(), uri);
        if (file == null) throw new FileNotFoundException("Unknown photo capture URI");
        // Only create files in create(), so a late open cannot recreate a discarded capture.
        int access = ParcelFileDescriptor.parseMode(mode) & ~ParcelFileDescriptor.MODE_CREATE;
        return ParcelFileDescriptor.open(file, access);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File file = captureFile(getContext(), uri);
        String[] columns = projection != null ? projection
                : new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(columns, 1);
        if (file != null && file.isFile()) {
            MatrixCursor.RowBuilder row = cursor.newRow();
            for (String column : columns) {
                if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add(file.getName());
                else if (OpenableColumns.SIZE.equals(column)) row.add(file.length());
                else row.add(null);
            }
        }
        return cursor;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }
}
