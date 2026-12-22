package dev.pico.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Display;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.function.Consumer;

/** Streams bounded JPEG observations from one Android-authorized projection session. */
final class LiveScreen implements AutoCloseable {
    private static final int MAX_SIDE = 1440;
    private static final long FRAME_INTERVAL_MS = 1000;
    private final Context context;
    private final Consumer<byte[]> frames;
    private final Consumer<String> errors;
    private final Object lock = new Object();

    private boolean closed, paused;
    private long lastFrame;
    private int width, height, dpi;
    private HandlerThread worker;
    private Handler handler;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private DisplayManager displays;

    private final MediaProjection.Callback projectionCallback = new MediaProjection.Callback() {
        @Override public void onStop() {
            fail("Screen sharing stopped. Start a new session to share your screen again.");
        }

        @Override public void onCapturedContentResize(int width, int height) {
            resize(width, height);
        }
    };

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { }
        @Override public void onDisplayRemoved(int id) { }
        @Override public void onDisplayChanged(int id) {
            if (id == Display.DEFAULT_DISPLAY && Build.VERSION.SDK_INT < 34) {
                DisplayMetrics metrics = screenMetrics();
                resize(metrics.widthPixels, metrics.heightPixels);
            }
        }
    };

    LiveScreen(Context context, Consumer<byte[]> frames, Consumer<String> errors) {
        this.context = context;
        this.frames = frames;
        this.errors = errors;
    }

    void start(int resultCode, Intent data) {
        synchronized (lock) {
            if (closed || worker != null || resultCode != Activity.RESULT_OK || data == null)
                throw new IllegalStateException("Screen sharing was not authorized.");
            worker = new HandlerThread("Pico-live-screen");
            worker.start();
            handler = new Handler(worker.getLooper());
            displays = context.getSystemService(DisplayManager.class);
            DisplayMetrics metrics = screenMetrics();
            dpi = metrics.densityDpi;
            setSize(metrics.widthPixels, metrics.heightPixels);
            MediaProjectionManager manager = context.getSystemService(MediaProjectionManager.class);
            if (manager == null) throw new IllegalStateException("Screen sharing is unavailable.");
            projection = manager.getMediaProjection(resultCode, data);
            if (projection == null) throw new IllegalStateException("Screen sharing is unavailable.");
            projection.registerCallback(projectionCallback, handler);
            reader = createReader();
            display = projection.createVirtualDisplay("Pico screen sharing", width, height, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);
            if (display == null) throw new IllegalStateException("Screen sharing could not start.");
            if (Build.VERSION.SDK_INT < 34 && displays != null)
                displays.registerDisplayListener(displayListener, handler);
        }
    }

    private DisplayMetrics screenMetrics() {
        DisplayMetrics metrics = new DisplayMetrics();
        Display source = displays == null ? null : displays.getDisplay(Display.DEFAULT_DISPLAY);
        if (source != null) source.getRealMetrics(metrics);
        else metrics.setTo(context.getResources().getDisplayMetrics());
        return metrics;
    }

    private void setSize(int originalWidth, int originalHeight) {
        if (originalWidth < 1 || originalHeight < 1) throw new IllegalArgumentException("Invalid screen dimensions.");
        double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(originalWidth, originalHeight));
        width = Math.max(1, (int) Math.round(originalWidth * scale));
        height = Math.max(1, (int) Math.round(originalHeight * scale));
    }

    private ImageReader createReader() {
        ImageReader result = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        result.setOnImageAvailableListener(this::imageReady, handler);
        return result;
    }

    private void resize(int sourceWidth, int sourceHeight) {
        try {
            synchronized (lock) {
                if (closed || display == null || sourceWidth < 1 || sourceHeight < 1) return;
                int oldWidth = width, oldHeight = height;
                setSize(sourceWidth, sourceHeight);
                if (oldWidth == width && oldHeight == height) return;
                ImageReader previous = reader;
                reader = paused ? null : createReader();
                try {
                    display.resize(width, height, dpi);
                    display.setSurface(paused ? null : reader.getSurface());
                } finally {
                    if (previous != null) previous.close();
                }
            }
        } catch (RuntimeException unavailable) {
            fail("Screen sharing could not resize. Start a new session to reconnect.");
        }
    }

    void pause(boolean pause) {
        try {
            synchronized (lock) {
                if (closed || paused == pause) return;
                paused = pause;
                if (display == null) return;
                if (paused) {
                    display.setSurface(null);
                    if (reader != null) reader.close();
                    reader = null;
                } else {
                    reader = createReader();
                    display.setSurface(reader.getSurface());
                }
            }
        } catch (RuntimeException unavailable) {
            fail("Screen sharing stopped. Start a new session to reconnect.");
        }
    }

    private void imageReady(ImageReader source) {
        try {
            byte[] jpeg;
            synchronized (lock) {
                if (closed || source != reader) return;
                try (Image image = source.acquireLatestImage()) {
                    if (image == null || paused) return;
                    long now = SystemClock.elapsedRealtime();
                    if (lastFrame != 0 && now - lastFrame < FRAME_INTERVAL_MS) return;
                    lastFrame = now;
                    jpeg = encode(image);
                }
            }
            synchronized (lock) {
                if (closed || paused || source != reader) return;
            }
            frames.accept(jpeg);
        } catch (RuntimeException | OutOfMemoryError unavailable) {
            fail("A screen image could not be processed. Start a new session to reconnect.");
        }
    }

    private static byte[] encode(Image image) {
        int w = image.getWidth(), h = image.getHeight();
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer pixels = plane.getBuffer();
        int stride = plane.getRowStride(), pixelStride = plane.getPixelStride();
        int rowBytes = (w - 1) * pixelStride + 4;
        byte[] row = new byte[rowBytes];
        int[] colors = new int[w * h];
        int base = pixels.position();
        for (int y = 0; y < h; y++) {
            pixels.position(base + y * stride);
            pixels.get(row);
            for (int x = 0; x < w; x++) {
                int at = x * pixelStride;
                colors[y * w + x] = 0xff000000 | (row[at] & 255) << 16
                        | (row[at + 1] & 255) << 8 | (row[at + 2] & 255);
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(colors, w, h, Bitmap.Config.ARGB_8888);
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output))
                throw new IllegalStateException("Could not encode screen image.");
            return output.toByteArray();
        } catch (java.io.IOException unavailable) {
            throw new IllegalStateException("Could not encode screen image.");
        } finally {
            bitmap.recycle();
        }
    }

    private void fail(String message) {
        synchronized (lock) {
            if (closed) return;
            release();
        }
        errors.accept(message);
    }

    @Override public void close() {
        synchronized (lock) { release(); }
    }

    private void release() {
        if (closed) return;
        closed = true;
        if (displays != null && Build.VERSION.SDK_INT < 34) {
            try { displays.unregisterDisplayListener(displayListener); } catch (RuntimeException ignored) { }
        }
        if (display != null) {
            try { display.release(); } catch (RuntimeException ignored) { }
            display = null;
        }
        if (reader != null) {
            try { reader.close(); } catch (RuntimeException ignored) { }
            reader = null;
        }
        if (projection != null) {
            try { projection.unregisterCallback(projectionCallback); } catch (RuntimeException ignored) { }
            try { projection.stop(); } catch (RuntimeException ignored) { }
            projection = null;
        }
        if (worker != null) worker.quitSafely();
    }
}
