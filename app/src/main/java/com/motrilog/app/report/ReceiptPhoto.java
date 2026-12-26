package com.motrilog.app.report;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;

import java.io.IOException;

/** Opens a photo from the camera, upright and small enough for a page. */
final class ReceiptPhoto {

    private ReceiptPhoto() {
    }

    /** The photo with its long side at most maxSize pixels, or null when it cannot be opened. */
    static Bitmap load(String path, int maxSize) {
        BitmapFactory.Options size = new BitmapFactory.Options();
        size.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, size);
        int longSide = Math.max(size.outWidth, size.outHeight);
        if (longSide <= 0) return null;

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = Math.max(1, longSide / maxSize); // rounded down to a power of two, so never too small
        // A PDF keeps every pixel of a photo as it is. With 5 or 6 bits for each colour instead of 8,
        // the file is less than a third of the size, and a receipt looks the same.
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap photo = BitmapFactory.decodeFile(path, options);
        if (photo == null) return null;

        float scale = Math.min(1, (float) maxSize / Math.max(photo.getWidth(), photo.getHeight()));
        Matrix upright = new Matrix();
        upright.postScale(scale, scale);
        upright.postRotate(degrees(path));
        return Bitmap.createBitmap(photo, 0, 0, photo.getWidth(), photo.getHeight(), upright, true);
    }

    /** Many cameras save the photo lying down and only note how to turn it. */
    private static int degrees(String path) {
        try {
            switch (new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (IOException e) {
            return 0;
        }
    }
}
