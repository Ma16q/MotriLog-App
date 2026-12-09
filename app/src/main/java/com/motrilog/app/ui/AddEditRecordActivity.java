package com.motrilog.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.databinding.ActivityAddEditRecordBinding;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.reminder.ReminderLogic;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.OdometerInput;
import com.motrilog.app.util.ServiceTypes;

import java.io.File;
import java.time.LocalDate;

/** Form to add or edit a maintenance record, with a receipt photo from the camera. */
public class AddEditRecordActivity extends BaseActivity {

    private static final String STATE_TYPE = "type";
    private static final String STATE_DATE = "date";
    private static final String STATE_RECEIPT = "receipt";
    private static final String STATE_PENDING_PHOTO = "pending_photo";

    private ActivityAddEditRecordBinding b;
    private DatabaseHelper db;
    private long vehicleId;
    private Vehicle vehicle;
    private MaintenanceRecord record; // null when adding

    private String selectedType;
    private LocalDate selectedDate;
    private String receiptPath;
    private String pendingPhotoPath;
    private OdometerInput odometerInput;

    /** Implicit Intent (ACTION_IMAGE_CAPTURE) through the TakePicture contract. */
    private final ActivityResultLauncher<Uri> takePicture =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), saved -> {
                if (saved != null && saved) {
                    if (receiptIsUnsaved()) removeFile(receiptPath);
                    receiptPath = pendingPhotoPath;
                    showReceipt();
                } else if (pendingPhotoPath != null) {
                    removeFile(pendingPhotoPath);
                }
                pendingPhotoPath = null;
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityAddEditRecordBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        db = DatabaseHelper.getInstance(this);

        vehicleId = getIntent().getLongExtra(EXTRA_VEHICLE_ID, -1);
        vehicle = db.getVehicle(vehicleId);
        long recordId = getIntent().getLongExtra(EXTRA_RECORD_ID, -1);
        if (recordId > 0) record = db.getRecord(recordId);
        if (vehicle == null) {
            finish();
            return;
        }
        enableUp(record == null ? R.string.title_add_record : R.string.title_edit_record);
        odometerInput = new OdometerInput(b.odometerInput, R.string.hint_odometer);

        b.dropServiceType.setSimpleItems(ServiceTypes.labels(this));
        b.dropServiceType.setOnItemClickListener((parent, view, position, id) -> {
            selectedType = ServiceTypes.ALL.get(position).key;
            b.tilServiceType.setError(null);
            updateReminderHint();
        });

        if (savedInstanceState != null) {
            selectedType = savedInstanceState.getString(STATE_TYPE);
            selectedDate = DateUtils.parse(savedInstanceState.getString(STATE_DATE));
            receiptPath = savedInstanceState.getString(STATE_RECEIPT);
            pendingPhotoPath = savedInstanceState.getString(STATE_PENDING_PHOTO);
        } else if (record != null) {
            selectedType = record.serviceType;
            selectedDate = DateUtils.parse(record.serviceDate);
            receiptPath = record.receiptPhotoPath;
            odometerInput.setKm(record.odometer);
            b.etCost.setText(record.cost > 0 ? Format.plain(record.cost) : "0");
            b.etWorkshopName.setText(record.workshopName);
            b.etWorkshopPhone.setText(record.workshopPhone);
            b.etNotes.setText(record.notes);
        } else {
            odometerInput.setKm(vehicle.currentOdometer);
            odometerInput.enableQuickAdd();
        }
        if (selectedDate == null) selectedDate = DateUtils.today();
        if (selectedType != null) b.dropServiceType.setText(ServiceTypes.label(this, selectedType), false);
        b.etDate.setText(DateUtils.display(selectedDate));
        b.etDate.setOnClickListener(v -> DateUtils.pickDate(this, selectedDate, d -> {
            selectedDate = d;
            b.etDate.setText(DateUtils.display(d));
        }));

        // The reminder option is only offered when a new service is logged.
        b.cbReminder.setVisibility(record == null ? View.VISIBLE : View.GONE);
        b.tvReminderHint.setVisibility(record == null ? View.VISIBLE : View.GONE);
        updateReminderHint();

        b.btnTakePhoto.setOnClickListener(v -> takePhoto());
        b.btnCallWorkshop.setOnClickListener(v -> callWorkshop());
        b.imgReceipt.setOnClickListener(v -> openReceipt());
        b.btnSave.setOnClickListener(v -> save());
        showReceipt();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_TYPE, selectedType);
        out.putString(STATE_DATE, selectedDate != null ? selectedDate.toString() : null);
        out.putString(STATE_RECEIPT, receiptPath);
        out.putString(STATE_PENDING_PHOTO, pendingPhotoPath);
    }

    /** Explains what will happen to the reminder of this service type (default life span). */
    private void updateReminderHint() {
        if (record != null) return;
        if (selectedType == null) {
            b.tvReminderHint.setText(R.string.reminder_hint_pick_type);
            b.cbReminder.setChecked(false);
            b.cbReminder.setEnabled(false);
            return;
        }
        boolean hasExisting = !db.getMaintenanceReminders(vehicleId, selectedType).isEmpty();
        ServiceTypes.Type t = ServiceTypes.find(selectedType);
        if (hasExisting) {
            b.tvReminderHint.setText(R.string.reminder_hint_existing);
            b.cbReminder.setEnabled(true);
            b.cbReminder.setChecked(true);
        } else if (t != null && t.hasDefaultInterval()) {
            b.tvReminderHint.setText(getString(R.string.reminder_hint_default, intervalText(t)));
            b.cbReminder.setEnabled(true);
            b.cbReminder.setChecked(true);
        } else {
            b.tvReminderHint.setText(R.string.reminder_hint_none);
            b.cbReminder.setChecked(false);
            b.cbReminder.setEnabled(false);
        }
    }

    private String intervalText(ServiceTypes.Type t) {
        String km = t.defaultKm > 0 ? Format.km(this, t.defaultKm) : null;
        String days = t.defaultDays > 0 ? getResources().getQuantityString(R.plurals.days, t.defaultDays, t.defaultDays) : null;
        if (km != null && days != null) return getString(R.string.interval_km_or_days, km, days);
        return km != null ? km : days;
    }

    private void takePhoto() {
        File dir = new File(getFilesDir(), "receipts");
        if (!dir.exists() && !dir.mkdirs()) return;
        File file = new File(dir, "receipt_" + System.currentTimeMillis() + ".jpg");
        pendingPhotoPath = file.getAbsolutePath();
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
        try {
            takePicture.launch(uri);
        } catch (ActivityNotFoundException e) {
            pendingPhotoPath = null;
            Toast.makeText(this, R.string.error_no_camera, Toast.LENGTH_SHORT).show();
        }
    }

    private void showReceipt() {
        if (receiptPath == null || !new File(receiptPath).exists()) {
            b.imgReceipt.setVisibility(View.GONE);
            return;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = 4; // small preview, saves memory
        Bitmap bmp = BitmapFactory.decodeFile(receiptPath, opts);
        b.imgReceipt.setImageBitmap(bmp);
        b.imgReceipt.setVisibility(bmp != null ? View.VISIBLE : View.GONE);
    }

    /** Implicit Intent: view the full receipt photo in the gallery app. */
    private void openReceipt() {
        if (receiptPath == null) return;
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", new File(receiptPath));
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "image/jpeg");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.error_no_app, Toast.LENGTH_SHORT).show();
        }
    }

    /** Implicit Intent: open the dialer with the workshop number (no CALL_PHONE permission needed). */
    private void callWorkshop() {
        String phone = text(b.etWorkshopPhone.getText());
        if (phone.isEmpty()) {
            b.tilWorkshopPhone.setError(getString(R.string.error_phone_empty));
            return;
        }
        b.tilWorkshopPhone.setError(null);
        try {
            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.error_no_app, Toast.LENGTH_SHORT).show();
        }
    }

    private void save() {
        double cost = Format.parseDouble(b.etCost.getText());
        long odometer = odometerInput.getKm();
        String costText = text(b.etCost.getText());

        b.tilServiceType.setError(selectedType == null ? getString(R.string.error_required) : null);
        boolean costOk = !costText.isEmpty() && cost >= 0;
        b.tilCost.setError(costOk ? null : getString(R.string.error_cost));
        boolean dateOk = !selectedDate.isAfter(DateUtils.today());
        b.tilDate.setError(dateOk ? null : getString(R.string.error_future_date));
        if (selectedType == null || !costOk || !dateOk) return;

        boolean isNew = record == null;
        MaintenanceRecord r = isNew ? new MaintenanceRecord() : record;
        if (!isNew && r.receiptPhotoPath != null && !r.receiptPhotoPath.equals(receiptPath)) {
            removeFile(r.receiptPhotoPath); // photo was replaced
        }
        r.vehicleId = vehicleId;
        r.serviceType = selectedType;
        r.serviceDate = selectedDate.toString();
        r.odometer = odometer;
        r.cost = cost;
        r.workshopName = text(b.etWorkshopName.getText());
        r.workshopPhone = text(b.etWorkshopPhone.getText());
        r.notes = text(b.etNotes.getText());
        r.receiptPhotoPath = receiptPath;

        boolean remind = isNew && b.cbReminder.isChecked();
        android.content.Context app = getApplicationContext();
        String type = selectedType;
        LocalDate date = selectedDate;
        // Saved on the background thread; the details screen reloads after it (same thread).
        AppExecutors.db(() -> {
            if (isNew) db.insertRecord(r);
            else db.updateRecord(r);
            if (remind) ReminderLogic.onServiceLogged(app, vehicleId, type, date, odometer, true);
        });
        if (remind) Toast.makeText(this, R.string.reminder_updated, Toast.LENGTH_SHORT).show();
        receiptPath = null; // saved, do not delete in onDestroy
        finish();
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_record_title)
                .setMessage(R.string.delete_record_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    if (record.receiptPhotoPath != null) removeFile(record.receiptPhotoPath);
                    long id = record.id;
                    AppExecutors.db(() -> db.deleteRecord(id));
                    finish();
                })
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // A photo taken here but never saved is removed.
        if (isFinishing() && receiptIsUnsaved()) removeFile(receiptPath);
    }

    private static void removeFile(String path) {
        if (path != null) //noinspection ResultOfMethodCallIgnored
            new File(path).delete();
    }

    /** True when the current photo was taken in this screen and is not saved in the database. */
    private boolean receiptIsUnsaved() {
        return receiptPath != null && (record == null || !receiptPath.equals(record.receiptPhotoPath));
    }

    private static String text(CharSequence s) {
        return s == null ? "" : s.toString().trim();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (record != null) getMenuInflater().inflate(R.menu.menu_delete, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_delete) {
            confirmDelete();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
