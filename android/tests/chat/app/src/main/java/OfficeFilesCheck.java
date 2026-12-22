package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.os.Bundle;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static dev.pico.assistant.check.RouteCheck.method;

/** Round trips synthetic documents through the local reader and writer. */
final class OfficeFilesCheck {
    static void run(Instrumentation instrumentation, Bundle out) throws Exception {
        Class<?> type = instrumentation.getTargetContext().getClassLoader().loadClass("dev.pico.assistant.OfficeFiles");
        Method write = method(type, "write", OutputStream.class, String.class, String.class, String.class);
        Method read = method(type, "read", InputStream.class, String.class);
        String title = "Résumé & café";
        String body = "# Highlights\nनमस्ते, <tag> and 🌍.\n\n| Item | Value |\n| --- | --- |\n| ₹ | 42 |\n| Formula literal | =2+2 |\n\nAlpha\tBeta\nOne\tTwo";
        for (String extension : new String[]{"txt", "docx", "pptx", "xlsx"}) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            write.invoke(null, output, extension, title, body);
            byte[] document = output.toByteArray();
            String text = (String) read.invoke(null, new ByteArrayInputStream(document), extension);
            expect(text.contains("Résumé & café") && text.contains("नमस्ते") && text.contains("<tag>") &&
                    text.contains("🌍") && text.contains("₹") && text.contains("42") && text.contains("=2+2") &&
                    text.contains("Alpha") && text.contains("Beta"), extension + " lost Unicode or table content");
            if ("xlsx".equals(extension)) {
                String sheet = zipPart(document, "xl/worksheets/sheet1.xml");
                expect(sheet.contains("<v>42</v>") && sheet.contains("=2+2") && !sheet.contains("<f>"),
                        "Spreadsheet numeric or literal formula cells are unsafe");
            }
            if ("pptx".equals(extension)) expect(zipPart(document, "ppt/slideMasters/slideMaster1.xml").contains("sldMaster"),
                    "Presentation lacks slide master");
        }

        StringBuilder large = new StringBuilder();
        for (int i = 0; i < 16030; i++) large.append('x');
        String clipped = (String) read.invoke(null, new ByteArrayInputStream(large.toString().getBytes(StandardCharsets.UTF_8)), "txt");
        expect(clipped.length() <= 16000 && clipped.contains("clipped"), "Text clipping limit or notice missing");

        byte[] utf16 = "\ufeffनमस्ते".getBytes(StandardCharsets.UTF_16LE);
        expect("नमस्ते".equals(read.invoke(null, new ByteArrayInputStream(utf16), "md")), "BOM detection failed");

        ByteArrayOutputStream malicious = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(malicious)) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(("<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY ext SYSTEM \"file:///nonexistent\">]>"
                    + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
                    + "<w:body><w:p><w:r><w:t>&ext;</w:t></w:r></w:p></w:body></w:document>").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        try {
            read.invoke(null, new ByteArrayInputStream(malicious.toByteArray()), "docx");
            throw new AssertionError("External entity fixture was accepted");
        } catch (InvocationTargetException expected) {
            expect(expected.getCause() instanceof IOException, "Wrong malformed XML error");
        }
        out.putString("office_files", "TXT, DOCX, PPTX and XLSX round trips, tables, Unicode, clipping and DTD refusal passed");
    }

    private static String zipPart(byte[] archive, String name) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (name.equals(entry.getName())) {
                    ByteArrayOutputStream contents = new ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int length;
                    while ((length = zip.read(buffer)) >= 0) contents.write(buffer, 0, length);
                    return new String(contents.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            throw new IOException("Missing generated Office package part");
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
