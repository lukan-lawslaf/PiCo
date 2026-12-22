package dev.pico.assistant;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.OpenableColumns;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Bounded text extraction and self-contained OOXML exports. No Office runtime or network access. */
final class OfficeFiles {
    private static final int MAX_READ_CHARS = 16000;
    private static final int MAX_WRITE_CHARS = 60000;
    private static final int MAX_INPUT_BYTES = 16 * 1024 * 1024;
    private static final int MAX_INFLATED_BYTES = 32 * 1024 * 1024;
    private static final int MAX_XML_BYTES = 8 * 1024 * 1024;
    private static final int MAX_ENTRIES = 512;
    private static final long TIMEOUT_SECONDS = 12;
    private static final String CLIPPED = "\n\n[Document text clipped at the reading limit.]";
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String PPTX = "application/vnd.openxmlformats-officedocument.presentationml.presentation";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
    private static final String R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String REL = "http://schemas.openxmlformats.org/package/2006/relationships";
    private static final String CT = "http://schemas.openxmlformats.org/package/2006/content-types";
    private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String P = "http://schemas.openxmlformats.org/presentationml/2006/main";
    private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";
    private static final String S = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String OFFICE = "application/vnd.openxmlformats-officedocument.";
    private static final Pattern SLIDE = Pattern.compile("ppt/slides/slide([1-9][0-9]{0,8})\\.xml");
    private static final Pattern SHEET = Pattern.compile("xl/worksheets/sheet([1-9][0-9]{0,8})\\.xml");
    private static final ThreadPoolExecutor READER = new ThreadPoolExecutor(0, 1, 20, TimeUnit.SECONDS,
            new SynchronousQueue<>(), work -> {
                Thread thread = new Thread(work, "Pico-document-reader");
                thread.setDaemon(true);
                return thread;
            });

    static String[] mimeTypes() {
        return new String[]{"text/plain", "text/markdown", "text/x-markdown", "text/csv", "application/csv",
                "text/comma-separated-values", DOCX, PPTX, XLSX};
    }

    static String mime(String extension) {
        switch (extension) {
            case "txt": return "text/plain";
            case "md": return "text/markdown";
            case "csv": return "text/csv";
            case "docx": return DOCX;
            case "pptx": return PPTX;
            case "xlsx": return XLSX;
            default: throw new IllegalArgumentException("Unsupported file extension");
        }
    }

    static String read(Context context, Uri uri) throws IOException {
        CancellationSignal signal = new CancellationSignal();
        Future<String> work;
        try {
            work = READER.submit(() -> {
                String extension = extension(context, uri, signal);
                try (AssetFileDescriptor asset = context.getContentResolver().openAssetFileDescriptor(uri, "r", signal)) {
                    if (asset == null) throw new IOException("Couldn’t open this document.");
                    try (InputStream stream = asset.createInputStream()) {
                        return read(stream, extension);
                    }
                }
            });
        } catch (RejectedExecutionException busy) {
            throw new IOException("Another document is still being read. Retry in a moment.");
        }
        try {
            return work.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            work.cancel(true);
            signal.cancel();
            Thread.currentThread().interrupt();
            throw new IOException("Document reading canceled.");
        } catch (TimeoutException timeout) {
            work.cancel(true);
            signal.cancel();
            throw new IOException("Document reading timed out. Try a smaller file.");
        } catch (ExecutionException failure) {
            Throwable problem = failure.getCause();
            if (problem instanceof IOException) throw (IOException) problem;
            throw new IOException("Couldn’t open this document.");
        }
    }

    private static String extension(Context context, Uri uri, CancellationSignal signal) throws IOException {
        String name = "";
        try (Cursor cursor = context.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null, signal)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        }
        if (name != null) {
            int dot = name.lastIndexOf('.');
            if (dot >= 0) {
                String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
                if (Arrays.asList("txt", "md", "csv", "docx", "pptx", "xlsx").contains(ext)) return ext;
            }
        }
        String type = context.getContentResolver().getType(uri);
        if (DOCX.equals(type)) return "docx";
        if (PPTX.equals(type)) return "pptx";
        if (XLSX.equals(type)) return "xlsx";
        if ("text/plain".equals(type)) return "txt";
        if ("text/markdown".equals(type) || "text/x-markdown".equals(type)) return "md";
        if ("text/csv".equals(type) || "application/csv".equals(type) || "text/comma-separated-values".equals(type)) return "csv";
        throw new IOException("Choose a TXT, Markdown, CSV, Word, PowerPoint or Excel file.");
    }

    /** Reads a supplied fixture or document stream. The caller owns the stream. */
    static String read(InputStream input, String extension) throws IOException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        if ("txt".equals(extension) || "md".equals(extension) || "csv".equals(extension)) {
            return readText(input, deadline);
        }
        if (!"docx".equals(extension) && !"pptx".equals(extension) && !"xlsx".equals(extension)) {
            throw new IOException("Unsupported document type.");
        }
        Map<String, byte[]> parts = readArchive(input, extension, deadline);
        TextLimit result = new TextLimit();
        try {
            switch (extension) {
                case "docx":
                    if (!parts.containsKey("word/document.xml")) throw new IOException("Word document text is missing.");
                    extractWord(parts.get("word/document.xml"), result, deadline);
                    break;
                case "pptx":
                    List<Part> slides = ordered(parts, "ppt/presentation.xml", "ppt/_rels/presentation.xml.rels",
                            "sldId", "ppt/", SLIDE, "Slide", deadline);
                    if (slides.isEmpty()) throw new IOException("Presentation slides are missing.");
                    for (Part slide : slides) {
                        result.append("\n\n" + slide.label + "\n");
                        extractPresentation(parts.get(slide.path), result, deadline);
                        if (result.clipped) break;
                    }
                    break;
                case "xlsx":
                    List<Part> sheets = ordered(parts, "xl/workbook.xml", "xl/_rels/workbook.xml.rels",
                            "sheet", "xl/", SHEET, "Sheet", deadline);
                    if (sheets.isEmpty()) throw new IOException("Workbook sheets are missing.");
                    List<String> strings = sharedStrings(parts.get("xl/sharedStrings.xml"), deadline);
                    for (Part sheet : sheets) {
                        result.append("\n\n" + sheet.label + "\n");
                        extractSheet(parts.get(sheet.path), strings, result, deadline);
                        if (result.clipped) break;
                    }
                    break;
            }
        } catch (XmlPullParserException invalid) {
            throw new IOException("Document contains unsupported or invalid XML.", invalid);
        }
        return result.result();
    }

    private static String readText(InputStream input, long deadline) throws IOException {
        PushbackInputStream stream = new PushbackInputStream(new BoundedInput(input), 3);
        byte[] marker = new byte[3];
        int count = 0;
        while (count < marker.length) {
            int next = stream.read();
            if (next < 0) break;
            marker[count++] = (byte) next;
        }
        Charset encoding = StandardCharsets.UTF_8;
        int skip = 0;
        if (count >= 3 && marker[0] == (byte) 0xef && marker[1] == (byte) 0xbb && marker[2] == (byte) 0xbf) skip = 3;
        else if (count >= 2 && marker[0] == (byte) 0xff && marker[1] == (byte) 0xfe) {
            encoding = StandardCharsets.UTF_16LE;
            skip = 2;
        } else if (count >= 2 && marker[0] == (byte) 0xfe && marker[1] == (byte) 0xff) {
            encoding = StandardCharsets.UTF_16BE;
            skip = 2;
        }
        stream.unread(marker, skip, count - skip);
        InputStreamReader reader = new InputStreamReader(stream, encoding);
        TextLimit text = new TextLimit();
        char[] buffer = new char[4096];
        int n;
        while ((n = reader.read(buffer)) >= 0) {
            checkTime(deadline);
            text.append(new String(buffer, 0, n));
            if (text.clipped) break;
        }
        return text.result();
    }

    private static Map<String, byte[]> readArchive(InputStream input, String extension, long deadline) throws IOException {
        HashMap<String, byte[]> parts = new HashMap<>();
        byte[] buffer = new byte[8192];
        long inflated = 0;
        int entries = 0;
        try (ZipInputStream zip = new ZipInputStream(new BoundedInput(new FilterInputStream(input) {
            @Override public void close() { }
        }))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                checkTime(deadline);
                if (++entries > MAX_ENTRIES) throw new IOException("Document contains too many archive entries.");
                String name = entry.getName();
                ByteArrayOutputStream part = relevant(name, extension) ? new ByteArrayOutputStream() : null;
                int n;
                while ((n = zip.read(buffer)) >= 0) {
                    checkTime(deadline);
                    inflated += n;
                    if (inflated > MAX_INFLATED_BYTES) throw new IOException("Document exceeds the decompressed size limit.");
                    if (part != null) {
                        if (part.size() + n > MAX_XML_BYTES) throw new IOException("A document section is too large.");
                        part.write(buffer, 0, n);
                    }
                }
                if (part != null && parts.put(name, part.toByteArray()) != null) throw new IOException("Document contains duplicate sections.");
                zip.closeEntry();
            }
        }
        return parts;
    }

    private static boolean relevant(String name, String extension) {
        switch (extension) {
            case "docx": return "word/document.xml".equals(name);
            case "pptx": return SLIDE.matcher(name).matches() || "ppt/presentation.xml".equals(name) || "ppt/_rels/presentation.xml.rels".equals(name);
            case "xlsx": return SHEET.matcher(name).matches() || "xl/workbook.xml".equals(name) ||
                    "xl/_rels/workbook.xml.rels".equals(name) || "xl/sharedStrings.xml".equals(name);
            default: return false;
        }
    }

    private static XmlPullParser parser(byte[] xml) throws XmlPullParserException {
        XmlPullParser parser = Xml.newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        parser.setInput(new ByteArrayInputStream(xml), null);
        return parser;
    }

    private static int next(XmlPullParser parser, long deadline) throws XmlPullParserException, IOException {
        checkTime(deadline);
        int event = parser.nextToken();
        if (event == XmlPullParser.DOCDECL || (event == XmlPullParser.ENTITY_REF && parser.getText() == null)) {
            throw new IOException("Document contains unsupported entity declarations.");
        }
        return event;
    }

    private static boolean textEvent(int event) {
        return event == XmlPullParser.TEXT || event == XmlPullParser.CDSECT || event == XmlPullParser.ENTITY_REF;
    }

    private static void extractWord(byte[] part, TextLimit result, long deadline) throws IOException, XmlPullParserException {
        XmlPullParser xml = parser(part);
        boolean inText = false;
        int cells = 0;
        int event;
        while ((event = next(xml, deadline)) != XmlPullParser.END_DOCUMENT && !result.clipped) {
            if (textEvent(event) && inText) result.append(xml.getText());
            if (event == XmlPullParser.START_TAG && W.equals(xml.getNamespace())) {
                String tag = xml.getName();
                if ("t".equals(tag)) inText = true;
                else if ("tc".equals(tag)) cells++;
                else if ("tab".equals(tag)) result.append("\t");
                else if ("br".equals(tag) || "cr".equals(tag)) result.append("\n");
            } else if (event == XmlPullParser.END_TAG && W.equals(xml.getNamespace())) {
                String tag = xml.getName();
                if ("t".equals(tag)) inText = false;
                else if ("p".equals(tag)) result.append(cells > 0 ? " " : "\n");
                else if ("tc".equals(tag)) { cells--; result.append("\t"); }
                else if ("tr".equals(tag)) result.append("\n");
            }
        }
    }

    private static void extractPresentation(byte[] part, TextLimit result, long deadline) throws IOException, XmlPullParserException {
        XmlPullParser xml = parser(part);
        boolean inText = false;
        int event;
        while ((event = next(xml, deadline)) != XmlPullParser.END_DOCUMENT && !result.clipped) {
            if (textEvent(event) && inText) result.append(xml.getText());
            if (event == XmlPullParser.START_TAG && A.equals(xml.getNamespace()) && "t".equals(xml.getName())) inText = true;
            if (event == XmlPullParser.END_TAG && A.equals(xml.getNamespace())) {
                if ("t".equals(xml.getName())) inText = false;
                else if ("p".equals(xml.getName())) result.append("\n");
            }
        }
    }

    private static List<String> sharedStrings(byte[] part, long deadline) throws IOException, XmlPullParserException {
        List<String> strings = new ArrayList<>();
        if (part == null) return strings;
        XmlPullParser xml = parser(part);
        StringBuilder item = new StringBuilder();
        boolean inText = false;
        int event;
        while ((event = next(xml, deadline)) != XmlPullParser.END_DOCUMENT) {
            if (textEvent(event) && inText) item.append(xml.getText());
            if (event == XmlPullParser.START_TAG && S.equals(xml.getNamespace())) {
                if ("si".equals(xml.getName())) item.setLength(0);
                else if ("t".equals(xml.getName())) inText = true;
            } else if (event == XmlPullParser.END_TAG && S.equals(xml.getNamespace())) {
                if ("t".equals(xml.getName())) inText = false;
                else if ("si".equals(xml.getName())) {
                    if (strings.size() >= 100000) throw new IOException("Workbook contains too many shared strings.");
                    strings.add(item.toString());
                }
            }
        }
        return strings;
    }

    private static void extractSheet(byte[] part, List<String> strings, TextLimit result, long deadline) throws IOException, XmlPullParserException {
        XmlPullParser xml = parser(part);
        StringBuilder value = new StringBuilder();
        String type = "";
        int column = 0, nextColumn = 0;
        boolean inValue = false, formula = false;
        int event;
        while ((event = next(xml, deadline)) != XmlPullParser.END_DOCUMENT && !result.clipped) {
            if (textEvent(event) && inValue) value.append(xml.getText());
            if (event == XmlPullParser.START_TAG && S.equals(xml.getNamespace())) {
                String tag = xml.getName();
                if ("row".equals(tag)) nextColumn = 0;
                if ("c".equals(tag)) {
                    value.setLength(0);
                    formula = false;
                    type = nonnull(xml.getAttributeValue(null, "t"));
                    column = columnNumber(xml.getAttributeValue(null, "r"), nextColumn);
                } else if ("v".equals(tag) || "t".equals(tag)) inValue = true;
                else if ("f".equals(tag)) formula = true;
            } else if (event == XmlPullParser.END_TAG && S.equals(xml.getNamespace())) {
                String tag = xml.getName();
                if ("v".equals(tag) || "t".equals(tag)) inValue = false;
                else if ("c".equals(tag)) {
                    String cell = value.toString();
                    if ("s".equals(type)) {
                        try { cell = strings.get(Integer.parseInt(cell.trim())); }
                        catch (RuntimeException invalid) { cell = "[missing shared text]"; }
                    }
                    if (formula && cell.isEmpty()) cell = "[formula without cached value]";
                    if (nextColumn > 0) result.append("\t");
                    for (int blank = nextColumn; blank < column && blank < nextColumn + 64; blank++) result.append("\t");
                    if (column - nextColumn > 64) result.append("[column " + (column + 1) + "] ");
                    result.append(cell);
                    nextColumn = column + 1;
                } else if ("row".equals(tag)) result.append("\n");
            }
        }
    }

    private static int columnNumber(String ref, int fallback) {
        if (ref == null) return fallback;
        int value = 0, i = 0;
        while (i < ref.length() && ref.charAt(i) >= 'A' && ref.charAt(i) <= 'Z' && i < 3) {
            value = value * 26 + ref.charAt(i++) - 'A' + 1;
        }
        return value == 0 ? fallback : value - 1;
    }

    private static List<Part> ordered(Map<String, byte[]> parts, String document, String rels, String item,
                                      String prefix, Pattern pattern, String label, long deadline) throws IOException, XmlPullParserException {
        List<Part> result = new ArrayList<>();
        if (parts.containsKey(document) && parts.containsKey(rels)) {
            Map<String, String> targets = new HashMap<>();
            XmlPullParser relationships = parser(parts.get(rels));
            int event;
            while ((event = next(relationships, deadline)) != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && "Relationship".equals(relationships.getName()) &&
                        !"External".equalsIgnoreCase(relationships.getAttributeValue(null, "TargetMode"))) {
                    String id = relationships.getAttributeValue(null, "Id");
                    String target = nonnull(relationships.getAttributeValue(null, "Target"));
                    String path = target.startsWith("/") ? target.substring(1) : prefix + target;
                    if (pattern.matcher(path).matches() && parts.containsKey(path)) targets.put(id, path);
                }
            }
            XmlPullParser order = parser(parts.get(document));
            while ((event = next(order, deadline)) != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && item.equals(order.getName())) {
                    String path = targets.get(order.getAttributeValue(R, "id"));
                    if (path != null) {
                        String name = order.getAttributeValue(null, "name");
                        result.add(new Part(path, name == null ? label + " " + (result.size() + 1) : label + ": " + name));
                    }
                }
            }
            if (!result.isEmpty()) return result;
        }
        TreeMap<Integer, String> numericOrder = new TreeMap<>();
        for (String path : parts.keySet()) {
            Matcher match = pattern.matcher(path);
            if (match.matches()) numericOrder.put(Integer.parseInt(match.group(1)), path);
        }
        for (Map.Entry<Integer, String> part : numericOrder.entrySet()) result.add(new Part(part.getValue(), label + " " + part.getKey()));
        return result;
    }

    private static final class Part {
        final String path, label;
        Part(String path, String label) { this.path = path; this.label = label; }
    }

    private static final class TextLimit {
        final StringBuilder text = new StringBuilder();
        boolean clipped;

        void append(String value) {
            if (value == null || value.isEmpty()) return;
            int available = MAX_READ_CHARS - text.length();
            int count = Math.min(available, value.length());
            if (count < value.length()) clipped = true;
            if (count > 0) text.append(value, 0, count);
        }

        String result() {
            if (!clipped) return text.toString().trim();
            int end = MAX_READ_CHARS - CLIPPED.length();
            if (text.length() > end) text.setLength(end);
            if (text.length() > 0 && Character.isHighSurrogate(text.charAt(text.length() - 1))) text.setLength(text.length() - 1);
            return text.toString().trim() + CLIPPED;
        }
    }

    private static final class BoundedInput extends FilterInputStream {
        private long bytes;
        BoundedInput(InputStream input) { super(input); }
        @Override public int read() throws IOException {
            int value = super.read();
            if (value >= 0) count(1);
            return value;
        }
        @Override public int read(byte[] buffer, int off, int length) throws IOException {
            int n = super.read(buffer, off, length);
            if (n > 0) count(n);
            return n;
        }
        private void count(int amount) throws IOException {
            bytes += amount;
            if (bytes > MAX_INPUT_BYTES) throw new IOException("Document exceeds the 16 MiB input limit.");
        }
    }

    private static void checkTime(long deadline) throws IOException {
        if (Thread.currentThread().isInterrupted() || System.nanoTime() > deadline) throw new IOException("Document reading timed out or was canceled.");
    }

    /** Writes a real, self-contained Office file or UTF-8 text, leaving the destination open. */
    static void write(OutputStream out, String extension, String title, String text) throws IOException {
        title = nonnull(title).trim();
        if (title.isEmpty()) title = "Pico document";
        text = nonnull(text);
        if (text.length() > MAX_WRITE_CHARS || title.length() > 200) throw new IOException("Draft exceeds the document export limit.");
        if ("txt".equals(extension)) {
            out.write((title + "\n\n" + text).getBytes(StandardCharsets.UTF_8));
            out.flush();
            return;
        }
        if (!"docx".equals(extension) && !"pptx".equals(extension) && !"xlsx".equals(extension)) throw new IOException("Unsupported export format.");
        List<Block> blocks = blocks(text);
        try (ZipOutputStream zip = new ZipOutputStream(new FilterOutputStream(out) {
            @Override public void close() throws IOException { flush(); }
        })) {
            switch (extension) {
                case "docx": writeWord(zip, title, blocks); break;
                case "pptx": writePresentation(zip, title, blocks); break;
                case "xlsx": writeSheet(zip, title, blocks); break;
            }
        }
    }

    private static final class Block {
        final String text;
        final boolean heading;
        final List<String[]> table;
        Block(String text, boolean heading) { this.text = text; this.heading = heading; table = null; }
        Block(List<String[]> table) { this.table = table; text = ""; heading = false; }
    }

    private static List<Block> blocks(String text) throws IOException {
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        if (lines.length > 5000) throw new IOException("Draft contains too many lines.");
        List<Block> result = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.contains("|") && i + 1 < lines.length && markdownDivider(lines[i + 1])) {
                List<String[]> rows = new ArrayList<>();
                rows.add(pipeCells(line));
                i++;
                while (i + 1 < lines.length && lines[i + 1].contains("|") && !lines[i + 1].trim().isEmpty()) rows.add(pipeCells(lines[++i]));
                result.add(new Block(rows));
            } else if (line.contains("\t")) {
                List<String[]> rows = new ArrayList<>();
                rows.add(line.split("\t", -1));
                while (i + 1 < lines.length && lines[i + 1].contains("\t")) rows.add(lines[++i].split("\t", -1));
                result.add(new Block(rows));
            } else {
                boolean heading = line.matches("^#{1,6}\\s+.*");
                result.add(new Block(heading ? line.replaceFirst("^#{1,6}\\s+", "") : line, heading));
            }
        }
        for (Block block : result) if (block.table != null) for (String[] row : block.table) {
            if (row.length > 80) throw new IOException("A table has more than 80 columns.");
        }
        return result;
    }

    private static boolean markdownDivider(String line) {
        if (!line.contains("|")) return false;
        String[] cells = pipeCells(line);
        if (cells.length < 2) return false;
        for (String cell : cells) if (!cell.matches(":?-{3,}:?")) return false;
        return true;
    }

    private static String[] pipeCells(String line) {
        line = line.trim();
        if (line.startsWith("|")) line = line.substring(1);
        if (line.endsWith("|") && !line.endsWith("\\|")) line = line.substring(0, line.length() - 1);
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '\\' && i + 1 < line.length() && line.charAt(i + 1) == '|') cell.append(line.charAt(++i));
            else if (ch == '|') { cells.add(cell.toString().trim()); cell.setLength(0); }
            else cell.append(ch);
        }
        cells.add(cell.toString().trim());
        return cells.toArray(new String[0]);
    }

    private static void writeWord(ZipOutputStream zip, String title, List<Block> blocks) throws IOException {
        put(zip, "[Content_Types].xml", contentTypes(override("/word/document.xml", OFFICE + "wordprocessingml.document.main+xml")));
        put(zip, "_rels/.rels", relationships(relation("rId1", "officeDocument", "word/document.xml")));
        StringBuilder body = new StringBuilder("<w:document xmlns:w=\"").append(W).append("\"><w:body>");
        body.append(wordParagraph(title, 40, true));
        for (Block block : blocks) {
            if (block.table == null) body.append(wordParagraph(block.text, block.heading ? 30 : 22, block.heading));
            else body.append(wordTable(block.table));
        }
        body.append("<w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/><w:pgMar w:top=\"1000\" w:right=\"1000\" w:bottom=\"1000\" w:left=\"1000\" w:header=\"500\" w:footer=\"500\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>");
        put(zip, "word/document.xml", body.toString());
    }

    private static String wordParagraph(String text, int halfPoints, boolean bold) {
        return "<w:p><w:pPr><w:spacing w:after=\"120\"/></w:pPr><w:r><w:rPr>" + (bold ? "<w:b/>" : "") +
                "<w:sz w:val=\"" + halfPoints + "\"/></w:rPr><w:t xml:space=\"preserve\">" + escape(text) + "</w:t></w:r></w:p>";
    }

    private static String wordTable(List<String[]> rows) {
        int columns = 1;
        for (String[] row : rows) columns = Math.max(columns, row.length);
        int width = 10000 / columns;
        StringBuilder table = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"10000\" w:type=\"dxa\"/><w:tblBorders>");
        for (String side : new String[]{"top", "left", "bottom", "right", "insideH", "insideV"}) {
            table.append("<w:").append(side).append(" w:val=\"single\" w:sz=\"4\" w:color=\"CBD5E1\"/>");
        }
        table.append("</w:tblBorders></w:tblPr><w:tblGrid>");
        for (int i = 0; i < columns; i++) table.append("<w:gridCol w:w=\"").append(width).append("\"/>");
        table.append("</w:tblGrid>");
        for (int r = 0; r < rows.size(); r++) {
            table.append("<w:tr>");
            if (r == 0) table.append("<w:trPr><w:tblHeader/></w:trPr>");
            String[] row = rows.get(r);
            for (int c = 0; c < columns; c++) {
                table.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(width).append("\" w:type=\"dxa\"/>");
                if (r == 0) table.append("<w:shd w:fill=\"E2E8F0\"/>");
                table.append("</w:tcPr>").append(wordParagraph(c < row.length ? row[c] : "", 20, r == 0)).append("</w:tc>");
            }
            table.append("</w:tr>");
        }
        return table.append("</w:tbl><w:p/>").toString();
    }

    private static final class SheetRow {
        final String[] cells;
        final boolean heading;
        SheetRow(String[] cells, boolean heading) { this.cells = cells; this.heading = heading; }
    }

    private static void writeSheet(ZipOutputStream zip, String title, List<Block> blocks) throws IOException {
        List<SheetRow> rows = new ArrayList<>();
        rows.add(new SheetRow(new String[]{title}, true));
        for (Block block : blocks) {
            if (block.table == null) rows.add(new SheetRow(new String[]{block.text}, block.heading));
            else for (int i = 0; i < block.table.size(); i++) rows.add(new SheetRow(block.table.get(i), i == 0));
        }
        int[] widths = new int[80];
        int columns = 1, cells = 0;
        for (SheetRow row : rows) {
            columns = Math.max(columns, row.cells.length);
            cells += row.cells.length;
            for (int c = 0; c < row.cells.length; c++) widths[c] = Math.max(widths[c], Math.min(48, row.cells[c].length() + 3));
        }
        if (cells > 40000) throw new IOException("Draft contains too many spreadsheet cells.");
        String types = override("/xl/workbook.xml", OFFICE + "spreadsheetml.sheet.main+xml") +
                override("/xl/worksheets/sheet1.xml", OFFICE + "spreadsheetml.worksheet+xml") +
                override("/xl/styles.xml", OFFICE + "spreadsheetml.styles+xml");
        put(zip, "[Content_Types].xml", contentTypes(types));
        put(zip, "_rels/.rels", relationships(relation("rId1", "officeDocument", "xl/workbook.xml")));
        put(zip, "xl/workbook.xml", "<workbook xmlns=\"" + S + "\" xmlns:r=\"" + R + "\"><sheets><sheet name=\"Pico\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
        put(zip, "xl/_rels/workbook.xml.rels", relationships(relation("rId1", "worksheet", "worksheets/sheet1.xml") + relation("rId2", "styles", "styles.xml")));
        put(zip, "xl/styles.xml", sheetStyles());
        StringBuilder sheet = new StringBuilder("<worksheet xmlns=\"").append(S).append("\"><sheetFormatPr defaultRowHeight=\"18\"/><cols>");
        for (int c = 0; c < columns; c++) {
            widths[c] = Math.max(14, widths[c]);
            sheet.append("<col min=\"").append(c + 1).append("\" max=\"").append(c + 1).append("\" width=\"").append(widths[c]).append("\" customWidth=\"1\"/>");
        }
        sheet.append("</cols><sheetData>");
        for (int i = 0; i < rows.size(); i++) {
            SheetRow row = rows.get(i);
            int lines = 1;
            for (int c = 0; c < row.cells.length; c++) lines = Math.max(lines, (row.cells[c].length() + widths[c] - 1) / widths[c]);
            sheet.append("<row r=\"").append(i + 1).append("\" ht=\"").append(Math.min(409, lines * 18 + 6)).append("\" customHeight=\"1\">");
            for (int c = 0; c < row.cells.length; c++) {
                String value = row.cells[c];
                // Excel limits text in one cell to 32,767 UTF-16 units.
                if (value.length() > 32767) throw new IOException("A spreadsheet cell exceeds the Excel text limit.");
                String reference = columnName(c) + (i + 1);
                sheet.append("<c r=\"").append(reference).append("\" s=\"").append(row.heading ? 1 : 0).append("\"");
                if (!row.heading && value.matches("-?(0|[1-9][0-9]{0,11})(\\.[0-9]{1,6})?") && value.length() <= 15) {
                    sheet.append(" t=\"n\"><v>").append(value).append("</v></c>");
                } else {
                    sheet.append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(escape(value)).append("</t></is></c>");
                }
            }
            sheet.append("</row>");
        }
        put(zip, "xl/worksheets/sheet1.xml", sheet.append("</sheetData></worksheet>").toString());
    }

    private static String sheetStyles() {
        return "<styleSheet xmlns=\"" + S + "\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Arial\"/></font>" +
                "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Arial\"/></font></fonts>" +
                "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>" +
                "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF252846\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>" +
                "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
                "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
                "<cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf>" +
                "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf></cellXfs>" +
                "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>";
    }

    private static String columnName(int number) {
        StringBuilder name = new StringBuilder();
        for (int n = number + 1; n > 0; n = (n - 1) / 26) name.insert(0, (char) ('A' + (n - 1) % 26));
        return name.toString();
    }

    private static final class SlideContent {
        final String title;
        final List<String> lines = new ArrayList<>();
        SlideContent(String title) { this.title = title; }
    }

    private static List<SlideContent> slides(String title, List<Block> blocks) throws IOException {
        List<SlideContent> slides = new ArrayList<>();
        SlideContent slide = new SlideContent(shortTitle(title) ? title : "Pico presentation");
        slides.add(slide);
        if (!shortTitle(title)) slide.lines.addAll(wrap(title, 54));
        for (Block block : blocks) {
            if (block.heading && shortTitle(block.text)) {
                slide = new SlideContent(block.text);
                slides.add(slide);
                continue;
            }
            List<String> content = new ArrayList<>();
            if (block.table == null) content.addAll(wrap(block.text, 54));
            else for (String[] row : block.table) content.addAll(wrap(String.join("  |  ", row), 54));
            for (String line : content) {
                if (slide.lines.size() >= 8) {
                    slide = new SlideContent(slide.title);
                    slides.add(slide);
                }
                slide.lines.add(line);
            }
        }
        if (slides.size() > 250) throw new IOException("Draft would exceed 250 slides.");
        return slides;
    }

    private static boolean shortTitle(String title) {
        return !title.isEmpty() && title.codePointCount(0, title.length()) <= 66;
    }

    private static List<String> wrap(String text, int limit) {
        ArrayList<String> lines = new ArrayList<>();
        String remaining = text.trim();
        while (remaining.codePointCount(0, remaining.length()) > limit) {
            int cut = remaining.offsetByCodePoints(0, limit);
            int space = remaining.lastIndexOf(' ', cut);
            if (space > cut / 2 && space <= cut) cut = space;
            lines.add(remaining.substring(0, cut));
            remaining = remaining.substring(cut).trim();
        }
        lines.add(remaining);
        return lines;
    }

    private static void writePresentation(ZipOutputStream zip, String title, List<Block> blocks) throws IOException {
        List<SlideContent> slides = slides(title, blocks);
        StringBuilder types = new StringBuilder(override("/ppt/presentation.xml", OFFICE + "presentationml.presentation.main+xml"))
                .append(override("/ppt/slideMasters/slideMaster1.xml", OFFICE + "presentationml.slideMaster+xml"))
                .append(override("/ppt/slideLayouts/slideLayout1.xml", OFFICE + "presentationml.slideLayout+xml"))
                .append(override("/ppt/theme/theme1.xml", OFFICE + "theme+xml"));
        StringBuilder ids = new StringBuilder();
        StringBuilder rels = new StringBuilder(relation("rId1", "slideMaster", "slideMasters/slideMaster1.xml"));
        for (int n = 1; n <= slides.size(); n++) {
            types.append(override("/ppt/slides/slide" + n + ".xml", OFFICE + "presentationml.slide+xml"));
            ids.append("<p:sldId id=\"").append(255 + n).append("\" r:id=\"rId").append(n + 1).append("\"/>");
            rels.append(relation("rId" + (n + 1), "slide", "slides/slide" + n + ".xml"));
        }
        put(zip, "[Content_Types].xml", contentTypes(types.toString()));
        put(zip, "_rels/.rels", relationships(relation("rId1", "officeDocument", "ppt/presentation.xml")));
        put(zip, "ppt/presentation.xml", "<p:presentation" + presentationNamespaces() + "><p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst>" +
                "<p:sldIdLst>" + ids + "</p:sldIdLst><p:sldSz cx=\"12192000\" cy=\"6858000\" type=\"screen16x9\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/></p:presentation>");
        put(zip, "ppt/_rels/presentation.xml.rels", relationships(rels.toString()));
        put(zip, "ppt/slideMasters/slideMaster1.xml", slideMaster());
        put(zip, "ppt/slideMasters/_rels/slideMaster1.xml.rels", relationships(relation("rId1", "slideLayout", "../slideLayouts/slideLayout1.xml") + relation("rId2", "theme", "../theme/theme1.xml")));
        put(zip, "ppt/slideLayouts/slideLayout1.xml", "<p:sldLayout" + presentationNamespaces() + " type=\"blank\" preserve=\"1\"><p:cSld name=\"Blank\">" + groupStart() + "</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>");
        put(zip, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", relationships(relation("rId1", "slideMaster", "../slideMasters/slideMaster1.xml")));
        put(zip, "ppt/theme/theme1.xml", presentationTheme());
        for (int n = 1; n <= slides.size(); n++) {
            SlideContent slide = slides.get(n - 1);
            String body = "<p:sld" + presentationNamespaces() + "><p:cSld><p:bg><p:bgPr>" + fill("111226") + "<a:effectLst/></p:bgPr></p:bg>" + groupStart() +
                    textBox(2, "Title", 685800, 400000, 10820400, 1180000, wrap(slide.title, 44), 3200, "FFDB68", true) +
                    textBox(3, "Body", 685800, 1690000, 10820400, 4750000, slide.lines, 2200, "F6F5FF", false) +
                    "</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>";
            put(zip, "ppt/slides/slide" + n + ".xml", body);
            put(zip, "ppt/slides/_rels/slide" + n + ".xml.rels", relationships(relation("rId1", "slideLayout", "../slideLayouts/slideLayout1.xml")));
        }
    }

    private static String slideMaster() {
        return "<p:sldMaster" + presentationNamespaces() + "><p:cSld>" + groupStart() + "</p:spTree></p:cSld>" +
                "<p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/>" +
                "<p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst><p:txStyles><p:titleStyle/><p:bodyStyle/><p:otherStyle/></p:txStyles></p:sldMaster>";
    }

    private static String presentationNamespaces() {
        return " xmlns:p=\"" + P + "\" xmlns:a=\"" + A + "\" xmlns:r=\"" + R + "\"";
    }

    private static String groupStart() {
        return "<p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>";
    }

    private static String textBox(int id, String name, long x, long y, long width, long height,
                                  List<String> lines, int size, String color, boolean bold) {
        StringBuilder box = new StringBuilder("<p:sp><p:nvSpPr><p:cNvPr id=\"").append(id).append("\" name=\"").append(name)
                .append("\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"").append(x).append("\" y=\"").append(y)
                .append("\"/><a:ext cx=\"").append(width).append("\" cy=\"").append(height).append("\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/><a:ln><a:noFill/></a:ln></p:spPr><p:txBody><a:bodyPr wrap=\"square\" lIns=\"0\" rIns=\"0\" tIns=\"0\" bIns=\"0\"/><a:lstStyle/>");
        for (String line : lines) {
            box.append("<a:p><a:pPr><a:lnSpc><a:spcPct val=\"115000\"/></a:lnSpc></a:pPr><a:r><a:rPr lang=\"en-US\" sz=\"").append(size).append("\" b=\"").append(bold ? "1" : "0")
                    .append("\">").append(fill(color)).append("<a:latin typeface=\"Arial\"/></a:rPr><a:t>").append(escape(line)).append("</a:t></a:r><a:endParaRPr lang=\"en-US\" sz=\"").append(size).append("\"/></a:p>");
        }
        if (lines.isEmpty()) box.append("<a:p/>");
        return box.append("</p:txBody></p:sp>").toString();
    }

    private static String presentationTheme() {
        String[] names = {"dk1", "lt1", "dk2", "lt2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink"};
        String[] colors = {"111226", "F6F5FF", "252846", "DDE0F4", "FFDB68", "B4B0CF", "4062BB", "46A39B", "D98395", "829D77", "5388FF", "A879DD"};
        StringBuilder scheme = new StringBuilder("<a:clrScheme name=\"Pico\">");
        for (int i = 0; i < names.length; i++) scheme.append("<a:").append(names[i]).append("><a:srgbClr val=\"").append(colors[i]).append("\"/></a:").append(names[i]).append(">");
        scheme.append("</a:clrScheme>");
        String fonts = "<a:fontScheme name=\"Pico\"><a:majorFont><a:latin typeface=\"Arial\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont><a:minorFont><a:latin typeface=\"Arial\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme>";
        String solid = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>";
        String line = "<a:ln w=\"12700\">" + solid + "<a:prstDash val=\"solid\"/></a:ln>";
        String effect = "<a:effectStyle><a:effectLst/></a:effectStyle>";
        String formatting = "<a:fmtScheme name=\"Pico\"><a:fillStyleLst>" + solid + solid + solid + "</a:fillStyleLst><a:lnStyleLst>" + line + line + line +
                "</a:lnStyleLst><a:effectStyleLst>" + effect + effect + effect + "</a:effectStyleLst><a:bgFillStyleLst>" + solid + solid + solid + "</a:bgFillStyleLst></a:fmtScheme>";
        return "<a:theme xmlns:a=\"" + A + "\" name=\"Pico\"><a:themeElements>" + scheme + fonts + formatting + "</a:themeElements></a:theme>";
    }

    private static String fill(String color) { return "<a:solidFill><a:srgbClr val=\"" + color + "\"/></a:solidFill>"; }

    private static String contentTypes(String overrides) {
        return "<Types xmlns=\"" + CT + "\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>" + overrides + "</Types>";
    }

    private static String override(String part, String type) { return "<Override PartName=\"" + part + "\" ContentType=\"" + type + "\"/>"; }

    private static String relationships(String entries) { return "<Relationships xmlns=\"" + REL + "\">" + entries + "</Relationships>"; }

    private static String relation(String id, String type, String target) {
        return "<Relationship Id=\"" + id + "\" Type=\"" + R + "/" + type + "\" Target=\"" + target + "\"/>";
    }

    private static void put(ZipOutputStream zip, String name, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write((XML + xml).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String escape(String text) {
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            switch (cp) {
                case '&': result.append("&amp;"); break;
                case '<': result.append("&lt;"); break;
                case '>': result.append("&gt;"); break;
                case '"': result.append("&quot;"); break;
                case '\'': result.append("&apos;"); break;
                default:
                    if (cp == 9 || cp == 10 || cp == 13 || (cp >= 32 && cp <= 0xd7ff) ||
                            (cp >= 0xe000 && cp <= 0xfffd) || (cp >= 0x10000 && cp <= 0x10ffff)) result.appendCodePoint(cp);
                    else result.append('\ufffd');
            }
        }
        return result.toString();
    }

    private static String nonnull(String value) { return value == null ? "" : value; }
}
