package com.motrilog.app.report;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Picture;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.motrilog.app.R;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.model.OdometerReading;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.ServiceTypes;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws the history of a car on A4 pages, for its buyer: in the app's language and direction,
 * always in the light colours. The same drawing goes into a PDF, or onto bitmaps in the tests.
 */
public final class SaleReport {

    /** What the seller lets the buyer see. */
    public static final class Options {
        public boolean receipts = true;
        public boolean workshops = true;
        public boolean notes = true;
        public boolean costs = false;
        public boolean plate = false;
    }

    /** Where the pages go: a PDF, a recording to count them, or bitmaps. */
    interface Pages {
        Canvas start(int number);

        void finish();
    }

    /** A4 in points (1/72 inch), as PDF pages are measured. */
    static final int WIDTH = 595;
    static final int HEIGHT = 842;
    private static final float MARGIN = 40;
    private static final float FOOTER = 46;
    private static final float CONTENT = WIDTH - 2 * MARGIN;

    private final Context c;
    private final CarHistory h;
    private final Options o;
    private final boolean rtl;
    private final List<OdometerReading> goodReadings = new ArrayList<>();
    /** Number of each receipt, the same in the service log and on the photo pages. */
    private final List<MaintenanceRecord> receipts = new ArrayList<>();

    private final int ink, inkSoft, line, navy, amber, red, tile;

    // State while drawing
    private Pages pages;
    private Canvas canvas;
    private int page;
    private int totalPages;
    private float y;

    public SaleReport(Context context, CarHistory history, Options options) {
        c = light(context);
        h = history;
        o = options;
        rtl = c.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        goodReadings.addAll(h.readings);
        goodReadings.removeAll(h.oddReadings);
        if (o.receipts) receipts.addAll(h.withReceipt);

        ink = color(R.color.ink);
        inkSoft = color(R.color.ink_secondary);
        line = color(R.color.outline);
        navy = color(R.color.navy_700);
        amber = color(R.color.amber_500);
        red = color(R.color.status_overdue);
        tile = color(R.color.surface_high);
    }

    /** Same language as the app, but never the dark colours: paper is white. */
    private static Context light(Context context) {
        Configuration config = new Configuration(context.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
        return context.createConfigurationContext(config);
    }

    private int color(int res) {
        return ContextCompat.getColor(c, res);
    }

    /** Writes the PDF. Call it on a background thread: receipt photos are opened here. */
    public void writePdf(OutputStream out) throws IOException {
        PdfDocument pdf = new PdfDocument();
        try {
            draw(new Pages() {
                private PdfDocument.Page current;

                @Override
                public Canvas start(int number) {
                    current = pdf.startPage(new PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create());
                    return current.getCanvas();
                }

                @Override
                public void finish() {
                    pdf.finishPage(current);
                }
            });
            pdf.writeTo(out);
        } finally {
            pdf.close();
        }
    }

    /** Draws every page; the first time only to count them, for "page 2 of 5". Returns the number of pages. */
    int draw(Pages target) {
        totalPages = 0;
        Picture picture = new Picture();
        totalPages = drawAll(new Pages() {
            @Override
            public Canvas start(int number) {
                return picture.beginRecording(WIDTH, HEIGHT);
            }

            @Override
            public void finish() {
                picture.endRecording();
            }
        });
        return drawAll(target);
    }

    private int drawAll(Pages target) {
        pages = target;
        page = 0;
        newPage();
        header();
        facts();
        chart();
        latest();
        log();
        receiptPages();
        endPage();
        return page;
    }

    // ------------------------------------------------------------------ sections

    private void header() {
        TextPaint label = paint(9, amber, true);
        TextPaint name = paint(22, 0xFFFFFFFF, true);
        TextPaint sub = paint(10, 0xCCFFFFFF, false);
        String title = c.getString(R.string.sale_report_title).toUpperCase(c.getResources().getConfiguration().getLocales().get(0));
        String car = CarCatalog.vehicleName(c, h.vehicle.make, h.vehicle.model, h.vehicle.year);
        List<String> parts = new ArrayList<>();
        if (!TextUtils.isEmpty(h.vehicle.color)) parts.add(c.getString(R.string.sale_report_color, h.vehicle.color));
        if (o.plate && !TextUtils.isEmpty(h.vehicle.plateNumber)) {
            parts.add(c.getString(R.string.sale_report_plate, h.vehicle.plateNumber));
        }
        parts.add(c.getString(R.string.sale_report_date, DateUtils.display(DateUtils.today())));
        String details = TextUtils.join("   •   ", parts);

        // The band grows with a long name, so the text never runs over its edge.
        float top = 26;
        float bottom = top + layout(title, label, CONTENT, 1).getHeight() + 4
                + layout(car, name, CONTENT, 3).getHeight() + 4
                + layout(details, sub, CONTENT, 2).getHeight() + 20;
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(navy);
        canvas.drawRect(0, 0, WIDTH, bottom, fill);
        fill.setColor(amber);
        canvas.drawRect(0, bottom, WIDTH, bottom + 4, fill);

        y = top;
        text(title, label, 0, CONTENT, 1);
        y += 4;
        text(car, name, 0, CONTENT, 3);
        y += 4;
        text(details, sub, 0, CONTENT, 2);
        y = bottom + 28;
    }

    private void facts() {
        List<String[]> tiles = new ArrayList<>();
        if (!goodReadings.isEmpty()) {
            OdometerReading last = goodReadings.get(goodReadings.size() - 1);
            tiles.add(new String[]{c.getString(R.string.sale_report_odometer), Format.km(c, last.reading),
                    c.getString(R.string.sale_report_read_on, DateUtils.display(last.readingDate))});
        } else {
            tiles.add(new String[]{c.getString(R.string.sale_report_odometer), "—",
                    c.getString(R.string.sale_report_no_reading)});
        }
        if (h.kmPerMonth > 0) {
            tiles.add(new String[]{c.getString(R.string.sale_report_per_month), Format.km(c, h.kmPerMonth),
                    c.getString(R.string.sale_report_from_readings)});
        }
        if (h.kmPerLiter > 0) {
            tiles.add(new String[]{c.getString(R.string.sale_report_consumption), Format.kmPerLiter(c, h.kmPerLiter),
                    c.getString(R.string.sale_report_from_fuel)});
        }
        int n = h.records.size();
        String period = n == 0 ? c.getString(R.string.sale_report_no_services_short)
                : DateUtils.display(h.records.get(n - 1).serviceDate) + " – " + DateUtils.display(h.records.get(0).serviceDate);
        tiles.add(new String[]{c.getString(R.string.sale_report_services), String.valueOf(n), period});
        if (n > 0 && h.knowsWhenTyped()) {
            int unknown = 0;
            for (MaintenanceRecord r : h.records) if (r.recordedOn == null) unknown++;
            String note = unknown > 0
                    ? c.getResources().getQuantityString(R.plurals.sale_report_typed_unknown, unknown, unknown)
                    : c.getString(R.string.sale_report_typed_note);
            tiles.add(new String[]{c.getString(R.string.sale_report_typed_on_time),
                    c.getString(R.string.sale_report_x_of_y, h.typedOnTime(), n), note});
        }
        if (!receipts.isEmpty()) {
            tiles.add(new String[]{c.getString(R.string.sale_report_receipts), String.valueOf(receipts.size()),
                    c.getString(R.string.sale_report_receipts_note)});
        }
        if (o.costs && n > 0) {
            tiles.add(new String[]{c.getString(R.string.sale_report_total_cost), Format.money(c, h.totalCost()),
                    c.getString(R.string.sale_report_services_only)});
        }

        float gap = 10;
        float w = (CONTENT - 2 * gap) / 3;
        float tileHeight = 66;
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(tile);
        for (int i = 0; i < tiles.size(); i++) {
            if (i % 3 == 0) {
                if (i > 0) y += tileHeight + gap;
                ensure(tileHeight);
            }
            float left = (i % 3) * (w + gap);
            float x = x(left, w);
            canvas.drawRoundRect(new RectF(x, y, x + w, y + tileHeight), 8, 8, fill);
            float top = y;
            y = top + 9;
            text(tiles.get(i)[0], paint(8, inkSoft, true), left + 10, w - 20);
            y += 2;
            text(tiles.get(i)[1], paint(15, ink, true), left + 10, w - 20);
            y += 2;
            text(tiles.get(i)[2], paint(7.5f, inkSoft, false), left + 10, w - 20, 2);
            y = top;
        }
        y += tileHeight + 20;
    }

    /** The odometer readings over time. Time goes left to right in both languages, as on any chart. */
    private void chart() {
        if (goodReadings.size() < 2) return;
        float height = 150;
        ensure(height + 34);
        title(c.getString(R.string.sale_report_chart));

        OdometerReading first = goodReadings.get(0);
        OdometerReading last = goodReadings.get(goodReadings.size() - 1);
        LocalDate start = DateUtils.parse(first.readingDate);
        long days = Math.max(1, ChronoUnit.DAYS.between(start, DateUtils.parse(last.readingDate)));
        long low = first.reading;
        long high = Math.max(low + 1, last.reading);

        TextPaint label = paint(7.5f, inkSoft, false);
        float labelWidth = 70;
        float left = MARGIN + labelWidth;
        float right = WIDTH - MARGIN;
        float top = y + 6;
        float bottom = y + height - 16;

        Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        grid.setColor(line);
        grid.setStrokeWidth(0.6f);
        canvas.drawLine(left, bottom, right, bottom, grid);
        canvas.drawLine(left, top, right, top, grid);
        drawLabel(Format.km(c, high), label, MARGIN, top - 4, labelWidth - 6);
        drawLabel(Format.km(c, low), label, MARGIN, bottom - 4, labelWidth - 6);

        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setColor(amber);
        stroke.setStrokeWidth(2);
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(navy);
        float px = 0, py = 0;
        for (int i = 0; i < goodReadings.size(); i++) {
            OdometerReading r = goodReadings.get(i);
            long d = ChronoUnit.DAYS.between(start, DateUtils.parse(r.readingDate));
            float x = left + (right - left) * d / days;
            float yy = bottom - (bottom - top) * (r.reading - low) / (float) (high - low);
            if (i > 0) canvas.drawLine(px, py, x, yy, stroke);
            px = x;
            py = yy;
        }
        for (OdometerReading r : goodReadings) {
            long d = ChronoUnit.DAYS.between(start, DateUtils.parse(r.readingDate));
            float x = left + (right - left) * d / days;
            float yy = bottom - (bottom - top) * (r.reading - low) / (float) (high - low);
            canvas.drawCircle(x, yy, 2.4f, dot);
        }
        Paint dates = new Paint(label);
        dates.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(DateUtils.display(first.readingDate), left, bottom + 12, dates);
        dates.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(DateUtils.display(last.readingDate), right, bottom + 12, dates);
        y += height + 14;
    }

    private void drawLabel(String s, TextPaint p, float x, float baseline, float width) {
        Paint copy = new Paint(p);
        copy.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(s, x + width, baseline + 3, copy);
    }

    /** The last time of each service with a life span, the next one due, and the documents. */
    private void latest() {
        if (h.latest.isEmpty() && h.documents.isEmpty()) return;
        ensure(70);
        title(c.getString(R.string.sale_report_latest));
        float col1 = CONTENT * 0.34f, col2 = CONTENT * 0.36f, col3 = CONTENT - col1 - col2;
        row(new String[]{c.getString(R.string.sale_report_col_service), c.getString(R.string.sale_report_col_last),
                c.getString(R.string.sale_report_col_next)}, new float[]{col1, col2, col3}, paint(8, inkSoft, true), null);
        for (CarHistory.Latest l : h.latest) {
            MaintenanceRecord r = l.record;
            String last = DateUtils.display(r.serviceDate) + (r.odometer > 0 ? "\n" + Format.km(c, r.odometer) : "");
            String next = "—";
            Integer nextColor = null;
            if (l.next != null) {
                List<String> due = new ArrayList<>();
                if (l.next.dueDate != null) due.add(DateUtils.display(l.next.dueDate));
                if (l.next.dueOdometer > 0) due.add(Format.km(c, l.next.dueOdometer));
                next = TextUtils.join(c.getString(R.string.sale_report_or), due);
                if (h.isOverdue(l.next)) {
                    next = c.getString(R.string.sale_report_overdue) + "\n" + next;
                    nextColor = red;
                }
            }
            row(new String[]{ServiceTypes.label(c, r.serviceType), last, next}, new float[]{col1, col2, col3},
                    paint(9.5f, ink, false), nextColor);
        }
        for (Reminder d : h.documents) {
            String due = DateUtils.display(d.dueDate);
            Integer dueColor = null;
            if (h.isOverdue(d)) {
                due = c.getString(R.string.sale_report_expired) + "\n" + due;
                dueColor = red;
            }
            row(new String[]{documentLabel(d.type), "—", due}, new float[]{col1, col2, col3}, paint(9.5f, ink, false), dueColor);
        }
        y += 16;
    }

    private String documentLabel(String type) {
        if (Reminder.TYPE_INSPECTION.equals(type)) return c.getString(R.string.rt_inspection);
        if (Reminder.TYPE_REGISTRATION.equals(type)) return c.getString(R.string.rt_registration);
        return c.getString(R.string.rt_insurance);
    }

    /** Every service, newest first. */
    private void log() {
        ensure(60);
        title(c.getString(R.string.sale_report_log));
        if (h.records.isEmpty()) {
            text(c.getString(R.string.sale_report_no_services), paint(10, inkSoft, false), 0, CONTENT);
            y += 16;
            return;
        }
        for (MaintenanceRecord r : h.records) {
            List<String> details = new ArrayList<>();
            if (o.workshops && !TextUtils.isEmpty(r.workshopName)) details.add(r.workshopName);
            if (o.costs) details.add(Format.money(c, r.cost));
            int number = receipts.indexOf(r) + 1;
            if (number > 0) details.add(c.getString(R.string.sale_report_receipt_no, number));
            String note = o.notes && !TextUtils.isEmpty(r.notes) ? r.notes : null;

            TextPaint bold = paint(10, ink, true);
            TextPaint small = paint(8.5f, inkSoft, false);
            String heading = ServiceTypes.label(c, r.serviceType);
            String when = DateUtils.display(r.serviceDate) + (r.odometer > 0 ? "   •   " + Format.km(c, r.odometer) : "");
            float needed = 30 + (details.isEmpty() ? 0 : 12) + (note == null ? 0 : layout(note, small, CONTENT, 4).getHeight());
            ensure(needed);

            float top = y;
            text(heading, bold, 0, CONTENT * 0.5f);
            float afterHeading = y;
            y = top;
            text(when, paint(9, inkSoft, false), CONTENT * 0.5f, CONTENT * 0.5f, 1, Layout.Alignment.ALIGN_OPPOSITE);
            y = Math.max(y, afterHeading) + 2;
            if (!details.isEmpty()) text(TextUtils.join("   •   ", details), small, 0, CONTENT);
            if (note != null) text(note, paint(8.5f, ink, false), 0, CONTENT, 4);
            y += 6;
            separator();
            y += 8;
        }
    }

    /** One photo for each numbered receipt, as large as the page allows. */
    private void receiptPages() {
        if (receipts.isEmpty()) return;
        endPage();
        newPage();
        title(c.getString(R.string.sale_report_receipts_title));
        float bottomLimit = HEIGHT - FOOTER - 8;
        for (int i = 0; i < receipts.size(); i++) {
            MaintenanceRecord r = receipts.get(i);
            Bitmap photo = h.photo(r);
            String caption = c.getString(R.string.sale_report_receipt_no, i + 1) + "   •   "
                    + ServiceTypes.label(c, r.serviceType) + "   •   " + DateUtils.display(r.serviceDate);
            float captionHeight = 18;
            float maxHeight = bottomLimit - (MARGIN + 30) - captionHeight; // a whole page under the title
            float w = CONTENT, ph = 60;
            if (photo != null) {
                float scale = Math.min(CONTENT / photo.getWidth(), maxHeight / photo.getHeight());
                w = photo.getWidth() * scale;
                ph = photo.getHeight() * scale;
            }
            ensure(captionHeight + ph);
            text(caption, paint(9, ink, true), 0, CONTENT);
            y += 4;
            if (photo != null) {
                float x = rtl ? WIDTH - MARGIN - w : MARGIN;
                canvas.drawBitmap(photo, null, new RectF(x, y, x + w, y + ph), new Paint(Paint.FILTER_BITMAP_FLAG));
            } else {
                text(c.getString(R.string.sale_report_photo_missing), paint(9, inkSoft, false), 0, CONTENT);
            }
            y += ph + 16;
        }
    }

    // ------------------------------------------------------------------ pages and text

    private void newPage() {
        page++;
        canvas = pages.start(page);
        canvas.drawColor(0xFFFFFFFF);
        y = MARGIN;
    }

    private void endPage() {
        footer();
        pages.finish();
    }

    /** Starts a new page when the next block does not fit on this one. */
    private void ensure(float height) {
        if (y + height <= HEIGHT - FOOTER - 8) return;
        endPage();
        newPage();
    }

    private void footer() {
        Paint p = new Paint();
        p.setColor(line);
        p.setStrokeWidth(0.6f);
        float top = HEIGHT - FOOTER;
        canvas.drawLine(MARGIN, top, WIDTH - MARGIN, top, p);
        float keep = y;
        y = top + 6;
        String count = totalPages > 0 ? c.getString(R.string.sale_report_page_of, page, totalPages)
                : c.getString(R.string.sale_report_page_of, page, page);
        text(c.getString(R.string.sale_report_disclaimer), paint(7, inkSoft, false), 0, CONTENT - 70, 3);
        y = top + 6;
        text(count, paint(7.5f, inkSoft, true), CONTENT - 70, 70, 1, Layout.Alignment.ALIGN_OPPOSITE);
        y = keep;
    }

    private void title(String s) {
        text(s, paint(12, navy, true), 0, CONTENT);
        y += 3;
        Paint p = new Paint();
        p.setColor(amber);
        p.setStrokeWidth(2);
        float x = x(0, 28);
        canvas.drawLine(x, y, x + 28, y, p);
        y += 10;
    }

    private void separator() {
        Paint p = new Paint();
        p.setColor(line);
        p.setStrokeWidth(0.5f);
        canvas.drawLine(MARGIN, y, WIDTH - MARGIN, y, p);
    }

    /** A table row: each cell may have two lines. The last cell can have its own colour. */
    private void row(String[] cells, float[] widths, TextPaint p, Integer lastColor) {
        float height = 0;
        for (int i = 0; i < cells.length; i++) height = Math.max(height, layout(cells[i], p, widths[i] - 8, 3).getHeight());
        ensure(height + 10);
        float top = y;
        float left = 0;
        for (int i = 0; i < cells.length; i++) {
            TextPaint cell = p;
            if (i == cells.length - 1 && lastColor != null) {
                cell = new TextPaint(p);
                cell.setColor(lastColor);
            }
            y = top;
            text(cells[i], cell, left, widths[i] - 8, 3);
            left += widths[i];
        }
        y = top + height + 5;
        separator();
        y += 5;
    }

    private TextPaint paint(float size, int color, boolean bold) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        if (bold) p.setTypeface(Typeface.DEFAULT_BOLD);
        return p;
    }

    private StaticLayout layout(String s, TextPaint p, float width, int maxLines) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, Math.max(1, (int) width))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(rtl ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
    }

    private void text(String s, TextPaint p, float left, float width) {
        text(s, p, left, width, 6);
    }

    private void text(String s, TextPaint p, float left, float width, int maxLines) {
        text(s, p, left, width, maxLines, Layout.Alignment.ALIGN_NORMAL);
    }

    /**
     * Draws text from "left" points after the start of the line, which is the right side in Arabic,
     * and moves y below it.
     */
    private void text(String s, TextPaint p, float left, float width, int maxLines, Layout.Alignment align) {
        StaticLayout l = StaticLayout.Builder.obtain(s, 0, s.length(), p, Math.max(1, (int) width))
                .setAlignment(align)
                .setTextDirection(rtl ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
        canvas.save();
        canvas.translate(x(left, width), y);
        l.draw(canvas);
        canvas.restore();
        y += l.getHeight();
    }

    /** Left edge on the page of a block that starts "left" points from the start of the line. */
    private float x(float left, float width) {
        return rtl ? WIDTH - MARGIN - left - width : MARGIN + left;
    }
}
