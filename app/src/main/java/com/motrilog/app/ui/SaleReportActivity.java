package com.motrilog.app.ui;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.databinding.ActivitySaleReportBinding;
import com.motrilog.app.databinding.ViewSaleReportOptionsBinding;
import com.motrilog.app.model.OdometerReading;
import com.motrilog.app.report.CarHistory;
import com.motrilog.app.report.SaleReport;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A PDF of a car's history for someone who wants to buy it: the seller chooses what the buyer sees,
 * looks at the real pages, then shares or saves the file.
 */
public class SaleReportActivity extends BaseActivity {

    private static final String PDF = "application/pdf";
    private static final String STATE_OPTIONS = "options";

    private ActivitySaleReportBinding b;
    private ViewSaleReportOptionsBinding options;
    private DatabaseHelper db;
    private long vehicleId;
    private CarHistory history;
    private final SaleReport.Options chosen = new SaleReport.Options();

    private File pdf;
    private ParcelFileDescriptor pdfFile;
    private PdfRenderer renderer;
    /** Only the newest PDF is shown when the seller changes a switch while one is being made. */
    private int generation;
    private final PagesAdapter pages = new PagesAdapter();

    private final ActivityResultLauncher<String> saveFile = registerForActivityResult(
            new ActivityResultContracts.CreateDocument(PDF), uri -> {
                if (uri != null) save(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivitySaleReportBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);
        vehicleId = getIntent().getLongExtra(EXTRA_VEHICLE_ID, -1);
        enableUp(R.string.title_sale_report);

        // The switches keep the seller's choice when the screen turns.
        if (savedInstanceState != null && savedInstanceState.getBooleanArray(STATE_OPTIONS) != null) {
            boolean[] s = savedInstanceState.getBooleanArray(STATE_OPTIONS);
            chosen.receipts = s[0];
            chosen.workshops = s[1];
            chosen.notes = s[2];
            chosen.costs = s[3];
            chosen.plate = s[4];
        }
        b.recyclerPages.setLayoutManager(new LinearLayoutManager(this));
        options = ViewSaleReportOptionsBinding.inflate(getLayoutInflater(), b.recyclerPages, false);
        bind(options.swReceipts, chosen.receipts, on -> chosen.receipts = on);
        bind(options.swWorkshops, chosen.workshops, on -> chosen.workshops = on);
        bind(options.swNotes, chosen.notes, on -> chosen.notes = on);
        bind(options.swCosts, chosen.costs, on -> chosen.costs = on);
        bind(options.swPlate, chosen.plate, on -> chosen.plate = on);

        b.recyclerPages.setAdapter(new ConcatAdapter(new HeaderAdapter(options.getRoot()), pages));
        b.btnShare.setOnClickListener(v -> share());
        b.btnSave.setOnClickListener(v -> saveFile.launch(pdf.getName()));

        loadInBackground(() -> CarHistory.load(db, vehicleId), h -> {
            if (h == null) {
                finish();
                return;
            }
            history = h;
            showOddReadings();
            build();
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putBooleanArray(STATE_OPTIONS,
                new boolean[]{chosen.receipts, chosen.workshops, chosen.notes, chosen.costs, chosen.plate});
    }

    private void bind(MaterialSwitch view, boolean value, Consumer<Boolean> onChange) {
        view.setChecked(value);
        view.setOnCheckedChangeListener((button, on) -> {
            onChange.accept(on);
            build();
        });
    }

    /**
     * The car's odometer is its highest reading, so one mistyped number would show as the car's odometer.
     * The report leaves such readings out, and the seller is told here before sharing.
     */
    private void showOddReadings() {
        if (history.oddReadings.isEmpty()) return;
        List<String> lines = new ArrayList<>();
        for (OdometerReading r : history.oddReadings) {
            lines.add("• " + getString(R.string.sale_report_odd_item, Format.km(this, r.reading), DateUtils.display(r.readingDate)));
        }
        options.tvOdd.setText(getString(R.string.sale_report_odd_message, String.join("\n", lines)));
        options.cardOdd.setVisibility(View.VISIBLE);
    }

    /** Makes the PDF on the background thread with the current choices, then shows its pages. */
    private void build() {
        if (history == null) return;
        int number = ++generation;
        b.btnShare.setEnabled(false);
        b.btnSave.setEnabled(false);
        SaleReport.Options now = copy(chosen);
        File dir = new File(getCacheDir(), "reports");
        File draft = new File(dir, "draft-" + number + ".pdf");
        loadInBackground(() -> {
            if (!dir.isDirectory() && !dir.mkdirs()) return false;
            try (OutputStream out = new FileOutputStream(draft)) {
                new SaleReport(this, history, now).writePdf(out);
                return true;
            } catch (IOException | RuntimeException e) {
                return false;
            }
        }, ok -> {
            if (number != generation) { // the seller changed something in the meantime
                //noinspection ResultOfMethodCallIgnored
                draft.delete();
                return;
            }
            if (!ok) {
                Toast.makeText(this, R.string.error_sale_report, Toast.LENGTH_LONG).show();
                b.btnShare.setEnabled(renderer != null); // the last PDF that was made is still there
                b.btnSave.setEnabled(renderer != null);
                return;
            }
            show(draft, dir);
        });
    }

    /** Opens the new file for the preview, under the name the buyer will see. */
    private void show(File draft, File dir) {
        closeRenderer();
        File named = new File(dir, fileName());
        if (pdf != null && !pdf.equals(named)) //noinspection ResultOfMethodCallIgnored
            pdf.delete();
        //noinspection ResultOfMethodCallIgnored
        named.delete();
        pdf = draft.renameTo(named) ? named : draft;
        File[] old = dir.listFiles(); // reports of other cars, made before
        if (old != null) {
            for (File f : old) {
                if (!f.equals(pdf) && !f.getName().startsWith("draft-")) //noinspection ResultOfMethodCallIgnored
                    f.delete();
            }
        }
        try {
            pdfFile = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(pdfFile);
        } catch (IOException e) {
            Toast.makeText(this, R.string.error_sale_report, Toast.LENGTH_LONG).show();
            return;
        }
        int count = renderer.getPageCount();
        options.tvPreview.setText(getResources().getQuantityString(R.plurals.sale_report_pages, count, count,
                Formatter.formatShortFileSize(this, pdf.length())));
        pages.notifyDataSetChanged();
        b.btnShare.setEnabled(true);
        b.btnSave.setEnabled(true);
    }

    /** "MotriLog - Toyota Camry 2021.pdf", without characters that a file name cannot have. */
    private String fileName() {
        String car = CarCatalog.vehicleName(this, history.vehicle.make, history.vehicle.model, history.vehicle.year);
        return ("MotriLog - " + car).replaceAll("[\\\\/:*?\"<>|]", " ").trim() + ".pdf";
    }

    private static SaleReport.Options copy(SaleReport.Options o) {
        SaleReport.Options c = new SaleReport.Options();
        c.receipts = o.receipts;
        c.workshops = o.workshops;
        c.notes = o.notes;
        c.costs = o.costs;
        c.plate = o.plate;
        return c;
    }

    /** Implicit Intent: send the PDF through any app (WhatsApp, e-mail, ...). */
    private void share() {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", pdf);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType(PDF);
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.setClipData(ClipData.newRawUri(pdf.getName(), uri)); // lets the chooser show the file
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, getString(R.string.sale_report_share)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.error_no_app, Toast.LENGTH_SHORT).show();
        }
    }

    /** Copies the PDF to the place the seller chose in the system file picker. */
    private void save(Uri uri) {
        File file = pdf;
        android.content.Context app = getApplicationContext();
        AppExecutors.load(() -> {
            try (InputStream in = new FileInputStream(file);
                 OutputStream out = app.getContentResolver().openOutputStream(uri)) {
                if (out == null) return false;
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
                return true;
            } catch (IOException e) {
                return false;
            }
        }, ok -> Toast.makeText(app, ok ? R.string.sale_report_saved : R.string.error_sale_report_save,
                Toast.LENGTH_SHORT).show());
    }

    private void closeRenderer() {
        if (renderer != null) renderer.close();
        renderer = null;
        try {
            if (pdfFile != null) pdfFile.close();
        } catch (IOException ignored) {
            // nothing left to do with it
        }
        pdfFile = null;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        closeRenderer();
    }

    // ------------------------------------------------------------------ preview

    /** The switches, scrolled with the pages. */
    private static class HeaderAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final View view;

        HeaderAdapter(View view) {
            this.view = view;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new RecyclerView.ViewHolder(view) {
            };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        }

        @Override
        public int getItemCount() {
            return 1;
        }
    }

    /** Each page of the real PDF, drawn by Android's PDF renderer when it scrolls into view. */
    private class PagesAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_report_page, parent, false);
            return new RecyclerView.ViewHolder(v) {
            };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            ImageView image = (ImageView) holder.itemView;
            if (renderer == null || position >= renderer.getPageCount()) return;
            int margin = (int) (32 * getResources().getDisplayMetrics().density);
            int width = Math.max(300, Math.min(1080, b.recyclerPages.getWidth() - margin));
            try (PdfRenderer.Page page = renderer.openPage(position)) {
                Bitmap bitmap = Bitmap.createBitmap(width, width * page.getHeight() / page.getWidth(), Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                image.setImageBitmap(bitmap);
            }
            image.setContentDescription(getString(R.string.sale_report_page_of, position + 1, renderer.getPageCount()));
        }

        @Override
        public int getItemCount() {
            return renderer == null ? 0 : renderer.getPageCount();
        }
    }
}
