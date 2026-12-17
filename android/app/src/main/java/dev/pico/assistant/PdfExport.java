package dev.pico.assistant;

import android.content.ContentResolver;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Locale;

/** Exports plain text to a PDF at a destination selected through Android's document picker. */
final class PdfExport {
    private static final int PAGE_WIDTH = 612;
    private static final int PAGE_HEIGHT = 792;
    private static final int MARGIN = 48;
    private static final int TEXT_WIDTH = PAGE_WIDTH - 2 * MARGIN;
    private static final int TEXT_HEIGHT = PAGE_HEIGHT - 2 * MARGIN;

    private PdfExport() {}

    static Intent createDocumentIntent(String title) {
        String filename = title == null ? "" : title.trim();
        filename = filename.replaceAll("[\\p{Cntrl}<>:\"/\\\\|?*]", "_");
        if (filename.isEmpty() || filename.equalsIgnoreCase(".pdf")) filename = "Pico response";
        if (!filename.toLowerCase(Locale.ROOT).endsWith(".pdf")) filename += ".pdf";
        return new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/pdf")
                .putExtra(Intent.EXTRA_TITLE, filename);
    }

    static void write(ContentResolver resolver, Uri uri, String text) throws IOException {
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            throw new IOException("Android did not provide a PDF destination.");
        }
        if (text == null || text.trim().isEmpty()) {
            throw new IOException("There is no text to export.");
        }

        String content = text.replace("\r\n", "\n").replace('\r', '\n');
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        StaticLayout layout = StaticLayout.Builder.obtain(content, 0, content.length(), paint, TEXT_WIDTH)
                .setLineSpacing(3, 1)
                .build();

        PdfDocument document = new PdfDocument();
        try {
            addPages(document, layout);
            try (OutputStream output = resolver.openOutputStream(uri, "wt")) {
                if (output == null) throw new IOException("Android could not open the PDF destination.");
                document.writeTo(output);
            }
        } finally {
            document.close();
        }
    }

    private static void addPages(PdfDocument document, StaticLayout layout) {
        int lineCount = layout.getLineCount();
        int pageNumber = 1;
        int firstLine = 0;
        while (firstLine < lineCount) {
            int top = layout.getLineTop(firstLine);
            int lastLine = firstLine;
            while (lastLine + 1 < lineCount && layout.getLineBottom(lastLine + 1) - top <= TEXT_HEIGHT) {
                lastLine++;
            }
            int height = layout.getLineBottom(lastLine) - top;
            PdfDocument.Page page = document.startPage(
                    new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber++).create());
            try {
                Canvas canvas = page.getCanvas();
                canvas.clipRect(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + height);
                canvas.translate(MARGIN, MARGIN - top);
                layout.draw(canvas);
            } finally {
                document.finishPage(page);
            }
            firstLine = lastLine + 1;
        }
    }
}
