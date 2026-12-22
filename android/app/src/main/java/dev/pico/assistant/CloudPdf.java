package dev.pico.assistant;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Renders a contiguous batch of PDF pages into bounded image inputs. */
final class CloudPdf {
    private static final int MAX_PAGES = 4;
    private static final int MAX_FILE_BYTES = 32 * 1024 * 1024;
    private static final int MAX_IMAGE_CHARS = 3 * 1024 * 1024;
    private static final int DATA_URL_PREFIX_LENGTH = "data:image/jpeg;base64,".length();
    private static final int[] RENDER_SIDES = {1600, 1200, 900};

    private CloudPdf() {}

    static JSONArray pages(Context context, Uri uri, int firstPage) throws IOException {
        if (firstPage < 1) throw new IOException("PDF page numbers start at 1");

        File copy = File.createTempFile("cloud-pdf-", ".pdf", context.getCacheDir());
        try {
            copyPdf(context, uri, copy);
            try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY);
                    PdfRenderer renderer = new PdfRenderer(descriptor)) {
                int firstIndex = firstPage - 1;
                int pageCount = renderer.getPageCount();
                if (firstIndex >= pageCount) throw new IOException("The requested PDF page does not exist");
                int batchCount = Math.min(MAX_PAGES, pageCount - firstIndex);
                JSONArray images = new JSONArray();
                int remaining = MAX_IMAGE_CHARS;
                for (int i = 0; i < batchCount; i++) {
                    int perPage = remaining / (batchCount - i);
                    // Each base64 block uses four ASCII characters for up to three bytes.
                    int byteLimit = (perPage - DATA_URL_PREFIX_LENGTH) / 4 * 3;
                    try (PdfRenderer.Page page = renderer.openPage(firstIndex + i)) {
                        String image = render(page, byteLimit);
                        if (image == null) {
                            if (images.length() == 0) throw new IOException("The PDF page exceeds the upload size limit");
                            break;
                        }
                        images.put(image);
                        remaining -= image.length();
                    }
                }
                return images;
            }
        } catch (SecurityException | IllegalArgumentException unreadable) {
            throw new IOException("Could not open the selected PDF", unreadable);
        } finally {
            copy.delete();
        }
    }

    private static void copyPdf(Context context, Uri uri, File copy) throws IOException {
        try (InputStream source = context.getContentResolver().openInputStream(uri);
                FileOutputStream destination = new FileOutputStream(copy)) {
            if (source == null) throw new IOException("Could not open the selected PDF");
            byte[] buffer = new byte[32 * 1024];
            int total = 0;
            int read;
            while ((read = source.read(buffer)) != -1) {
                if (read > MAX_FILE_BYTES - total) throw new IOException("PDFs must be 32 MiB or smaller");
                destination.write(buffer, 0, read);
                total += read;
            }
        }
    }

    private static String render(PdfRenderer.Page page, int byteLimit) throws IOException {
        int width = page.getWidth();
        int height = page.getHeight();
        if (width <= 0 || height <= 0) throw new IOException("The PDF has an invalid page size");

        for (int side : RENDER_SIDES) {
            double scale = (double) side / Math.max(width, height);
            Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int) Math.round(width * scale)),
                    Math.max(1, (int) Math.round(height * scale)), Bitmap.Config.ARGB_8888);
            try {
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                bitmap.setHasAlpha(false);
                String encoded = CloudImage.encode(bitmap, true, byteLimit);
                if (encoded != null) return encoded;
            } finally {
                bitmap.recycle();
            }
        }
        return null;
    }
}
