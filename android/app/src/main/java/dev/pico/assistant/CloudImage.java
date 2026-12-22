package dev.pico.assistant;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorSpace;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.util.Base64;
import android.util.Size;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Prepares a bounded, metadata-free image for the cloud request. */
final class CloudImage {
    private static final int MAX_SIDE = 2560;
    private static final int MAX_PIXELS = 3_000_000;
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final String PNG_PREFIX = "data:image/png;base64,";
    private static final String JPEG_PREFIX = "data:image/jpeg;base64,";

    private CloudImage() {}

    static Bitmap decodeLocal(Context context, Uri uri, String[] mimeType) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        Bitmap bitmap = Build.VERSION.SDK_INT >= 28
                ? decode(resolver, uri, mimeType)
                : decodeLegacy(resolver, uri, mimeType);
        if (Build.VERSION.SDK_INT >= 34 && bitmap.hasGainmap()) bitmap.setGainmap(null);
        return bitmap;
    }

    static String dataUrl(Context context, Uri uri) throws IOException {
        String[] mimeType = new String[1];
        try {
            Bitmap bitmap = decodeLocal(context, uri, mimeType);
            try {
                boolean photoFormat = "image/jpeg".equals(mimeType[0])
                        || "image/heic".equals(mimeType[0]) || "image/heif".equals(mimeType[0]);
                String result = encode(bitmap, !photoFormat || bitmap.hasAlpha(), MAX_BYTES);
                if (result == null) throw new IOException("The image exceeds the upload size limit");
                return result;
            } finally {
                bitmap.recycle();
            }
        } catch (IllegalArgumentException | SecurityException unreadable) {
            throw new IOException("Could not open the selected image", unreadable);
        }
    }

    private static Bitmap decode(ContentResolver resolver, Uri uri, String[] mimeType) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri), (decoder, info, source) -> {
            mimeType[0] = info.getMimeType();
            Size size = info.getSize();
            double scale = targetScale(size.getWidth(), size.getHeight());
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
            if (scale < 1) {
                decoder.setTargetSize(scaled(size.getWidth(), scale), scaled(size.getHeight(), scale));
            }
        });
    }

    private static Bitmap decodeLegacy(ContentResolver resolver, Uri uri, String[] mimeType) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream stream = open(resolver, uri)) {
            BitmapFactory.decodeStream(stream, null, options);
        }
        int width = options.outWidth;
        int height = options.outHeight;
        if (width <= 0 || height <= 0) throw new IOException("Could not decode the selected image");

        mimeType[0] = options.outMimeType;
        int sampleSize = 1;
        while (targetScale(width, height) < 1) {
            sampleSize *= 2;
            width = width / 2 + width % 2;
            height = height / 2 + height % 2;
        }
        options.inJustDecodeBounds = false;
        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB);

        int orientation = ExifInterface.ORIENTATION_NORMAL;
        if ("image/jpeg".equals(mimeType[0])) {
            try (InputStream stream = open(resolver, uri)) {
                orientation = new ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            }
        }
        try (InputStream stream = open(resolver, uri)) {
            Bitmap bitmap = BitmapFactory.decodeStream(stream, null, options);
            if (bitmap == null) throw new IOException("Could not decode the selected image");
            return orient(bitmap, orientation);
        }
    }

    private static InputStream open(ContentResolver resolver, Uri uri) throws IOException {
        InputStream stream = resolver.openInputStream(uri);
        if (stream == null) throw new IOException("Could not open the selected image");
        return stream;
    }

    private static double targetScale(int width, int height) {
        double sideScale = MAX_SIDE / (double) Math.max(width, height);
        double pixelScale = Math.sqrt(MAX_PIXELS / ((double) width * height));
        return Math.min(1, Math.min(sideScale, pixelScale));
    }

    private static int scaled(int dimension, double scale) {
        return Math.max(1, (int) (dimension * scale));
    }

    private static Bitmap orient(Bitmap bitmap, int orientation) {
        Matrix transform = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                transform.setScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                transform.setRotate(180);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                transform.setScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                transform.setRotate(90);
                transform.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                transform.setRotate(90);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                transform.setRotate(-90);
                transform.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                transform.setRotate(-90);
                break;
            default:
                return bitmap;
        }
        Bitmap oriented = null;
        try {
            oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), transform, false);
            return oriented;
        } finally {
            if (oriented != bitmap) bitmap.recycle();
        }
    }

    /** Returns null when neither lossless PNG nor JPEG fits the encoded byte budget. */
    static String encode(Bitmap bitmap, boolean preferPng, int byteLimit) throws IOException {
        EncodedImage output = new EncodedImage(byteLimit);
        if (preferPng && output.compress(bitmap, Bitmap.CompressFormat.PNG, 100)) {
            return output.dataUrl(PNG_PREFIX);
        }

        Bitmap opaque = bitmap;
        try {
            if (bitmap.hasAlpha()) {
                opaque = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(opaque);
                canvas.drawColor(Color.WHITE);
                canvas.drawBitmap(bitmap, 0, 0, null);
                opaque.setHasAlpha(false);
            }
            if (output.compress(opaque, Bitmap.CompressFormat.JPEG, 92)
                    || output.compress(opaque, Bitmap.CompressFormat.JPEG, 78)) {
                return output.dataUrl(JPEG_PREFIX);
            }
            return null;
        } finally {
            if (opaque != bitmap) opaque.recycle();
        }
    }

    private static final class EncodedImage extends ByteArrayOutputStream {
        private final int limit;
        private boolean overflow;

        EncodedImage(int limit) {
            super(Math.min(16 * 1024, limit));
            this.limit = limit;
        }

        boolean compress(Bitmap bitmap, Bitmap.CompressFormat format, int quality) throws IOException {
            reset();
            overflow = false;
            if (!bitmap.compress(format, quality, this) || (!overflow && count == 0)) {
                throw new IOException("Could not encode the image");
            }
            return !overflow;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            if (length > limit - count) overflow = true;
            if (!overflow) super.write(bytes, offset, length);
        }

        @Override
        public void write(int value) {
            if (count == limit) overflow = true;
            if (!overflow) super.write(value);
        }

        String dataUrl(String prefix) {
            return prefix + Base64.encodeToString(buf, 0, count, Base64.NO_WRAP);
        }
    }
}
