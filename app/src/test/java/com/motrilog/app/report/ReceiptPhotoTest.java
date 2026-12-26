package com.motrilog.app.report;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.ExifInterface;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // reads and draws the pixels, as a phone does
public class ReceiptPhotoTest {

    private File file;

    /** A wide photo, 3000 x 2000: its left half is red and its right half is blue. */
    @Before
    public void savePhoto() throws IOException {
        Bitmap photo = Bitmap.createBitmap(3000, 2000, Bitmap.Config.ARGB_8888);
        photo.eraseColor(Color.RED);
        Paint blue = new Paint();
        blue.setColor(Color.BLUE);
        new Canvas(photo).drawRect(1500, 0, 3000, 2000, blue);
        file = new File(RuntimeEnvironment.getApplication().getCacheDir(), "receipt.jpg");
        try (FileOutputStream out = new FileOutputStream(file)) {
            photo.compress(Bitmap.CompressFormat.JPEG, 90, out);
        }
    }

    @Test
    public void aBigPhotoIsMadeSmaller() {
        Bitmap photo = ReceiptPhoto.load(file.getPath(), 1100);
        assertEquals(1100, photo.getWidth());
        assertEquals(733, photo.getHeight(), 1);
    }

    @Test
    public void aSmallPhotoIsNotMadeBigger() {
        assertEquals(3000, ReceiptPhoto.load(file.getPath(), 5000).getWidth());
    }

    @Test
    public void aPhotoSavedLyingDownComesOutUpright() throws IOException {
        ExifInterface exif = new ExifInterface(file.getPath());
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, String.valueOf(ExifInterface.ORIENTATION_ROTATE_90));
        exif.saveAttributes();

        Bitmap photo = ReceiptPhoto.load(file.getPath(), 1100);
        assertEquals(733, photo.getWidth(), 1);
        assertEquals(1100, photo.getHeight());
        assertTrue("Turned to the right, its left half is on top", Color.red(photo.getPixel(300, 100)) > 200);
        assertTrue(Color.blue(photo.getPixel(300, 1000)) > 200);
    }

    @Test
    public void aBrokenPhotoIsLeftOut() throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write("not a photo".getBytes());
        }
        assertNull(ReceiptPhoto.load(file.getPath(), 1100));
        assertNull(ReceiptPhoto.load(file.getPath() + ".gone", 1100));
    }
}
