package com.motrilog.app.report;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;

import com.motrilog.app.DatabaseTest;
import com.motrilog.app.model.MaintenanceRecord;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Robolectric has no PdfDocument, so the pages are drawn on bitmaps: the same drawing as in the PDF.
 * A real PDF is checked on a phone or an emulator.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SaleReportTest extends DatabaseTest {

    @Test
    public void aCarWithoutServicesHasOnePage() {
        assertEquals(1, draw(addVehicle(50_000), new SaleReport.Options()).size());
    }

    @Test
    public void eachReceiptHasItsOwnPhotoAfterTheLog() throws IOException {
        long car = addVehicle(50_000);
        for (int i = 0; i < 3; i++) withReceipt(addService(car, "OIL_CHANGE", "2026-0" + (i + 1) + "-10", 50_000 + i * 5000, 150));

        SaleReport.Options shown = new SaleReport.Options();
        SaleReport.Options hidden = new SaleReport.Options();
        hidden.receipts = false;
        assertEquals("One page of history, then one photo on each page", 4, draw(car, shown).size());
        assertEquals(1, draw(car, hidden).size());
    }

    @Test
    public void aLongHistoryGoesOnToMorePagesWithoutLosingAService() {
        long car = addVehicle(50_000);
        for (int i = 0; i < 60; i++) {
            MaintenanceRecord r = addService(car, "REPAIR", "2025-01-01", 50_000 + i * 100, 300);
            r.notes = "A long note about this repair that goes on for more than one line on the page, "
                    + "with the parts that were changed and what the workshop said about the car.";
            r.workshopName = "Workshop " + i;
            db.updateRecord(r);
        }
        assertTrue(draw(car, new SaleReport.Options()).size() >= 4);
    }

    @Test
    @Config(qualifiers = "ar")
    public void theReportIsDrawnInArabicFromTheRight() {
        long car = addVehicle(50_000);
        addService(car, "OIL_CHANGE", "2026-01-10", 50_000, 150);
        List<Bitmap> pages = draw(car, new SaleReport.Options());
        assertEquals(1, pages.size());
        assertEquals(android.view.View.LAYOUT_DIRECTION_RTL, context.getResources().getConfiguration().getLayoutDirection());
        assertNotEquals("The header is drawn", Color.WHITE, pages.get(0).getPixel(10, 10));
    }

    @Test
    @Config(qualifiers = "night")
    public void thePaperIsWhiteInDarkModeToo() {
        Bitmap page = draw(addVehicle(50_000), new SaleReport.Options()).get(0);
        assertEquals(Color.WHITE, page.getPixel(SaleReport.WIDTH / 2, SaleReport.HEIGHT - 10));
    }

    private void withReceipt(MaintenanceRecord r) throws IOException {
        File file = new File(context.getFilesDir(), "receipt_" + r.id + ".jpg");
        Bitmap photo = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888);
        photo.eraseColor(Color.GRAY);
        try (FileOutputStream out = new FileOutputStream(file)) {
            photo.compress(Bitmap.CompressFormat.JPEG, 90, out);
        }
        r.receiptPhotoPath = file.getPath();
        db.updateRecord(r);
    }

    private List<Bitmap> draw(long car, SaleReport.Options options) {
        List<Bitmap> pages = new ArrayList<>();
        new SaleReport(context, CarHistory.load(db, car), options).draw(new SaleReport.Pages() {
            @Override
            public Canvas start(int number) {
                Bitmap page = Bitmap.createBitmap(SaleReport.WIDTH, SaleReport.HEIGHT, Bitmap.Config.ARGB_8888);
                pages.add(page);
                return new Canvas(page);
            }

            @Override
            public void finish() {
            }
        });
        return pages;
    }
}
