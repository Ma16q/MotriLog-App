package com.motrilog.app.ui;

import android.graphics.Color;
import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.motrilog.app.R;
import com.motrilog.app.util.AppExecutors;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Shared helpers for the app's screens: toolbar, loading bar, system bar insets and the back arrow. */
public abstract class BaseActivity extends AppCompatActivity {

    public static final String EXTRA_VEHICLE_ID = "vehicle_id";
    public static final String EXTRA_RECORD_ID = "record_id";
    public static final String EXTRA_FUEL_ID = "fuel_id";
    public static final String EXTRA_REMINDER_ID = "reminder_id";

    private LinearProgressIndicator loadingBar;
    private int runningLoads;

    /**
     * Puts a toolbar (with a loading bar) above the screen's layout. Since Android 15 apps
     * draw behind the status and navigation bars, so the toolbar and content are padded by their size.
     */
    @Override
    public void setContentView(View content) {
        EdgeToEdge.enable(this, SystemBarStyle.dark(Color.TRANSPARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        View appBar = getLayoutInflater().inflate(R.layout.view_toolbar, root, false);
        MaterialToolbar toolbar = appBar.findViewById(R.id.toolbar);
        loadingBar = appBar.findViewById(R.id.loadingBar);
        root.addView(appBar);
        root.addView(content, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        super.setContentView(root);
        setSupportActionBar(toolbar);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            toolbar.setPadding(0, bars.top, 0, 0);
            root.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, ime.bottom));
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /**
     * Loads data on the background thread while the loading bar is shown,
     * then passes the result to onLoaded on the UI thread.
     */
    protected <T> void loadInBackground(Supplier<T> work, Consumer<T> onLoaded) {
        setLoading(true);
        AppExecutors.load(work, result -> {
            setLoading(false);
            if (!isFinishing() && !isDestroyed()) onLoaded.accept(result);
        });
    }

    private void setLoading(boolean loading) {
        runningLoads += loading ? 1 : -1;
        if (loadingBar == null) return;
        if (runningLoads > 0) loadingBar.show();
        else loadingBar.hide();
    }

    protected void showDeleteDialog(int title, int message, Runnable onDelete) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, button) -> onDelete.run())
                .show();
    }

    /** Shows the back arrow in the toolbar. */
    protected void enableUp(int titleRes) {
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(titleRes);
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
