package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.nio.file.Files;

import static dev.pico.assistant.check.RouteCheck.method;

/** Verifies PDF export using synthetic text and a private content URI. */
final class PdfCheck {
    private static final Uri DESTINATION = Uri.parse("content://dev.pico.assistant.check.pdf/sample.pdf");

    static void run(Instrumentation test, Bundle out) throws Exception {
        Context context = test.getTargetContext();
        Class<?> exporter = context.getClassLoader().loadClass("dev.pico.assistant.PdfExport");
        Intent picker = (Intent) method(exporter, "createDocumentIntent", String.class)
                .invoke(null, "Pico / sample");
        if (!Intent.ACTION_CREATE_DOCUMENT.equals(picker.getAction())
                || !picker.hasCategory(Intent.CATEGORY_OPENABLE)
                || !"application/pdf".equals(picker.getType())
                || !"Pico _ sample.pdf".equals(picker.getStringExtra(Intent.EXTRA_TITLE))) {
            throw new AssertionError("Unexpected PDF destination intent");
        }
        out.putString("pdf_picker", "PDF document picker intent verified");

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            out.putString("pdf_rendering", "Skipped because the in-process provider needs Android 10 or newer");
            return;
        }
        StringBuilder text = new StringBuilder();
        for (int line = 1; line <= 120; line++) {
            if (line > 1) text.append('\n');
            text.append("Sample paragraph ").append(line)
                    .append(". Pico wraps this sentence to fit the printable area. ")
                    .append("This text continues long enough to exercise line wrapping.");
        }
        File pdf = File.createTempFile("pico-pdf-check", ".pdf", context.getCacheDir());
        try {
            ContentResolver resolver = ContentResolver.wrap(new DestinationProvider(pdf));
            method(exporter, "write", ContentResolver.class, Uri.class, String.class)
                    .invoke(null, resolver, DESTINATION, text.toString());
            try (ParcelFileDescriptor input = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
                    PdfRenderer renderer = new PdfRenderer(input)) {
                int pages = renderer.getPageCount();
                if (pages < 2) throw new AssertionError("Expected multiple PDF pages, got " + pages);
                for (int index = 0; index < pages; index++) {
                    try (PdfRenderer.Page page = renderer.openPage(index)) {
                        if (!hasRenderedText(page)) throw new AssertionError("Blank PDF page " + (index + 1));
                    }
                }
                out.putInt("pdf_pages", pages);
                out.putString("pdf_rendering", "Every page rendered with text");
            }
        } finally {
            Files.deleteIfExists(pdf.toPath());
        }
    }

    private static boolean hasRenderedText(PdfRenderer.Page page) {
        Bitmap bitmap = Bitmap.createBitmap(page.getWidth(), page.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.WHITE);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            int[] row = new int[bitmap.getWidth()];
            for (int y = 0; y < bitmap.getHeight(); y++) {
                bitmap.getPixels(row, 0, row.length, 0, y, row.length, 1);
                for (int pixel : row) {
                    if (Color.alpha(pixel) > 0 && Color.red(pixel) < 128) return true;
                }
            }
            return false;
        } finally {
            bitmap.recycle();
        }
    }

    private static final class DestinationProvider extends ContentProvider {
        private final File file;

        DestinationProvider(File file) { this.file = file; }

        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            if (!DESTINATION.equals(uri)) throw new FileNotFoundException(uri.toString());
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode));
        }

        @Override public boolean onCreate() { return true; }
        @Override public String getType(Uri uri) { return "application/pdf"; }

        @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            throw new UnsupportedOperationException();
        }

        @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
        @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
        @Override public int update(Uri uri, ContentValues values, String selection, String[] args) {
            throw new UnsupportedOperationException();
        }
    }
}
