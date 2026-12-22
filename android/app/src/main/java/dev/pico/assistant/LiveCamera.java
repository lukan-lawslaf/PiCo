package dev.pico.assistant;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.hardware.display.DisplayManager;
import android.media.ExifInterface;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Size;
import android.view.Display;
import android.view.Surface;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.function.Consumer;

/** Rear-camera JPEG observations with at most one capture request per second. */
final class LiveCamera implements AutoCloseable {
    private static final int MAX_SIDE = 1440;
    private static final long FRAME_INTERVAL_MS = 1000;
    private final Context context;
    private final Consumer<byte[]> frames;
    private final Consumer<String> errors;
    private final Object lock = new Object();
    private final Runnable captureNext = this::capture;
    private final Runnable captureTimeout = this::captureTimedOut;

    private boolean closed, paused, opening, capturing;
    private long lastFrame, lastCapture;
    private int openGeneration;
    private HandlerThread worker;
    private Handler handler;
    private CameraManager manager;
    private String cameraId;
    private int sensorOrientation;
    private Size size;
    private ImageReader reader;
    private CameraDevice camera;
    private CameraCaptureSession session;

    LiveCamera(Context context, Consumer<byte[]> frames, Consumer<String> errors) {
        this.context = context;
        this.frames = frames;
        this.errors = errors;
    }

    void start() throws CameraAccessException {
        synchronized (lock) {
            if (closed || worker != null) throw new IllegalStateException("Camera sharing is unavailable.");
            manager = context.getSystemService(CameraManager.class);
            if (manager == null) throw new IllegalStateException("No camera is available.");
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics info = manager.getCameraCharacteristics(id);
                if (!Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK)
                        .equals(info.get(CameraCharacteristics.LENS_FACING))) continue;
                StreamConfigurationMap map = info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                if (map == null) continue;
                Size candidate = selectSize(map.getOutputSizes(ImageFormat.JPEG));
                if (candidate == null) continue;
                cameraId = id;
                size = candidate;
                Integer orientation = info.get(CameraCharacteristics.SENSOR_ORIENTATION);
                sensorOrientation = orientation == null ? 0 : orientation;
                break;
            }
            if (cameraId == null) throw new IllegalStateException("No rear camera is available.");
            worker = new HandlerThread("Pico-live-camera");
            worker.start();
            handler = new Handler(worker.getLooper());
            openCamera();
        }
    }

    private static Size selectSize(Size[] sizes) {
        if (sizes == null) return null;
        Size best = null;
        Size smallest = null;
        for (Size candidate : sizes) {
            if (smallest == null || area(candidate) < area(smallest)) smallest = candidate;
            if (Math.max(candidate.getWidth(), candidate.getHeight()) <= MAX_SIDE
                    && (best == null || area(candidate) > area(best))) best = candidate;
        }
        return best == null ? smallest : best;
    }

    private static long area(Size size) { return (long) size.getWidth() * size.getHeight(); }

    private void openCamera() throws CameraAccessException {
        if (closed || paused || opening || camera != null) return;
        opening = true;
        int generation = ++openGeneration;
        CameraDevice.StateCallback callback = new CameraDevice.StateCallback() {
            @Override public void onOpened(CameraDevice device) {
                try {
                    synchronized (lock) {
                        if (generation != openGeneration) { device.close(); return; }
                        opening = false;
                        if (closed || paused) {
                            device.close();
                            if (closed) worker.quitSafely();
                            return;
                        }
                        camera = device;
                        createSession(device);
                    }
                } catch (CameraAccessException | RuntimeException unavailable) {
                    fail("Camera sharing could not start. Start a new session to reconnect.");
                }
            }

            @Override public void onDisconnected(CameraDevice device) { deviceUnavailable(device, generation); }
            @Override public void onError(CameraDevice device, int error) { deviceUnavailable(device, generation); }
        };
        try { manager.openCamera(cameraId, callback, handler); }
        catch (CameraAccessException | RuntimeException unavailable) {
            opening = false;
            throw unavailable;
        }
    }

    private void deviceUnavailable(CameraDevice device, int generation) {
        boolean active;
        synchronized (lock) {
            if (generation != openGeneration) { device.close(); return; }
            active = !closed && !paused && (camera == device || opening);
            opening = false;
            device.close();
            if (closed) worker.quitSafely();
        }
        if (active) fail("Camera sharing stopped. Start a new session to reconnect.");
    }

    private void createSession(CameraDevice device) throws CameraAccessException {
        reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.JPEG, 2);
        reader.setOnImageAvailableListener(this::imageReady, handler);
        device.createCaptureSession(Collections.singletonList(reader.getSurface()),
                new CameraCaptureSession.StateCallback() {
                    @Override public void onConfigured(CameraCaptureSession configured) {
                        synchronized (lock) {
                            if (closed || paused || camera != device) { configured.close(); return; }
                            session = configured;
                            handler.post(captureNext);
                        }
                    }

                    @Override public void onConfigureFailed(CameraCaptureSession failed) {
                        synchronized (lock) {
                            failed.close();
                            if (closed || paused || camera != device) return;
                        }
                        fail("The camera could not prepare a live image.");
                    }
                }, handler);
    }

    private void capture() {
        try {
            synchronized (lock) {
                if (closed || paused || capturing || camera == null || session == null) return;
                long now = SystemClock.elapsedRealtime();
                if (lastCapture != 0 && now - lastCapture < FRAME_INTERVAL_MS) {
                    handler.postDelayed(captureNext, FRAME_INTERVAL_MS - (now - lastCapture));
                    return;
                }
                CameraCaptureSession current = session;
                CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                request.addTarget(reader.getSurface());
                request.set(CaptureRequest.JPEG_QUALITY, (byte) 80);
                request.set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation());
                request.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                lastCapture = now;
                capturing = true;
                current.capture(request.build(), new CameraCaptureSession.CaptureCallback() {
                    @Override public void onCaptureFailed(CameraCaptureSession failed, CaptureRequest request,
                                                         CaptureFailure failure) {
                        synchronized (lock) {
                            if (closed || paused || session != failed) return;
                        }
                        fail("The camera could not capture a live image.");
                    }
                }, handler);
                handler.postDelayed(captureTimeout, 5000);
            }
        } catch (CameraAccessException | RuntimeException unavailable) {
            fail("Camera sharing stopped. Start a new session to reconnect.");
        }
    }

    private void captureTimedOut() {
        synchronized (lock) {
            if (closed || paused || !capturing) return;
        }
        fail("The camera did not return a live image. Start a new session to reconnect.");
    }

    private int jpegOrientation() {
        DisplayManager displays = context.getSystemService(DisplayManager.class);
        Display display = displays == null ? null : displays.getDisplay(Display.DEFAULT_DISPLAY);
        int rotation = display == null ? Surface.ROTATION_0 : display.getRotation();
        int degrees;
        switch (rotation) {
            case Surface.ROTATION_90: degrees = 90; break;
            case Surface.ROTATION_180: degrees = 180; break;
            case Surface.ROTATION_270: degrees = 270; break;
            default: degrees = 0;
        }
        return (sensorOrientation - degrees + 360) % 360;
    }

    private void imageReady(ImageReader source) {
        try {
            byte[] bytes;
            synchronized (lock) {
                if (closed || source != reader) return;
                try (Image image = source.acquireLatestImage()) {
                    if (image == null || paused) return;
                    long now = SystemClock.elapsedRealtime();
                    capturing = false;
                    handler.removeCallbacks(captureTimeout);
                    handler.postDelayed(captureNext, Math.max(0, FRAME_INTERVAL_MS - (now - lastCapture)));
                    if (lastFrame != 0 && now - lastFrame < FRAME_INTERVAL_MS) return;
                    lastFrame = now;
                    ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                    bytes = new byte[buffer.remaining()];
                    buffer.get(bytes);
                }
            }
            byte[] jpeg = orientAndScale(bytes);
            synchronized (lock) {
                if (closed || paused || source != reader) return;
            }
            if (jpeg != null) frames.accept(jpeg);
        } catch (IOException | RuntimeException | OutOfMemoryError unavailable) {
            fail("A camera image could not be processed. Start a new session to reconnect.");
        }
    }

    private static byte[] orientAndScale(byte[] bytes) throws IOException {
        ExifInterface exif = new ExifInterface(new ByteArrayInputStream(bytes));
        int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        int longest = Math.max(options.outWidth, options.outHeight);
        if (longest <= 0) throw new IOException("Invalid camera image.");
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (longest / options.inSampleSize >= MAX_SIDE * 2) options.inSampleSize *= 2;
        Bitmap original = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (original == null) throw new IOException("Invalid camera image.");
        Bitmap adjusted = original;
        try {
            Matrix transform = new Matrix();
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90: transform.setRotate(90); break;
                case ExifInterface.ORIENTATION_ROTATE_180: transform.setRotate(180); break;
                case ExifInterface.ORIENTATION_ROTATE_270: transform.setRotate(270); break;
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: transform.setScale(-1, 1); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: transform.setScale(1, -1); break;
                case ExifInterface.ORIENTATION_TRANSPOSE:
                    transform.setRotate(90); transform.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_TRANSVERSE:
                    transform.setRotate(-90); transform.postScale(-1, 1); break;
                default: break;
            }
            double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(original.getWidth(), original.getHeight()));
            transform.postScale((float) scale, (float) scale);
            if (!transform.isIdentity()) adjusted = Bitmap.createBitmap(original, 0, 0,
                    original.getWidth(), original.getHeight(), transform, true);
            try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                if (!adjusted.compress(Bitmap.CompressFormat.JPEG, 80, output))
                    throw new IOException("Could not encode camera image.");
                return output.toByteArray();
            }
        } finally {
            if (adjusted != original) adjusted.recycle();
            original.recycle();
        }
    }

    void pause(boolean pause) {
        try {
            synchronized (lock) {
                if (closed || paused == pause) return;
                paused = pause;
                if (paused) releaseCamera();
                else openCamera();
            }
        } catch (CameraAccessException | RuntimeException unavailable) {
            fail("Camera sharing stopped. Start a new session to reconnect.");
        }
    }

    private void releaseCamera() {
        capturing = false;
        if (handler != null) {
            handler.removeCallbacks(captureNext);
            handler.removeCallbacks(captureTimeout);
        }
        if (session != null) {
            try { session.close(); } catch (RuntimeException ignored) { }
            session = null;
        }
        if (camera != null) {
            try { camera.close(); } catch (RuntimeException ignored) { }
            camera = null;
        }
        if (reader != null) {
            try { reader.close(); } catch (RuntimeException ignored) { }
            reader = null;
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
        releaseCamera();
        // Keep the callback looper alive until an in-flight open can deliver and close its camera.
        if (worker != null && !opening) worker.quitSafely();
    }
}
