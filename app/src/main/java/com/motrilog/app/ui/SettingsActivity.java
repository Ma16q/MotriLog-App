package com.motrilog.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.motrilog.app.R;
import com.motrilog.app.data.Backup;
import com.motrilog.app.databinding.ActivitySettingsBinding;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;

import java.io.EOFException;
import java.io.IOException;
import java.util.function.Supplier;
import java.util.zip.ZipException;

/** App language, the day of the month for the odometer reminder, and the backup file. */
public class SettingsActivity extends BaseActivity {

    public static final String PREFS = "motrilog_prefs";
    public static final String KEY_ODOMETER_DAY = "odometer_day";
    public static final int DEFAULT_ODOMETER_DAY = 1;

    private static final String STATE_BACKUP = "backup";
    private static final String ZIP = "application/zip";

    private ActivitySettingsBinding b;
    private SharedPreferences prefs;
    private Uri chosenBackup; // waiting for the user to confirm the restore

    private final ActivityResultLauncher<String> createFile = registerForActivityResult(
            new ActivityResultContracts.CreateDocument(ZIP), uri -> {
                if (uri != null) saveBackup(uri);
            });
    private final ActivityResultLauncher<String[]> openFile = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) confirmRestore(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        enableUp(R.string.title_settings);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        String lang = currentLanguage();
        if (lang.equals("ar")) b.rbArabic.setChecked(true);
        else if (lang.equals("en")) b.rbEnglish.setChecked(true);
        else b.rbSystem.setChecked(true);

        showOdometerDay();
        b.btnSave.setOnClickListener(v -> save());
        b.btnExport.setOnClickListener(v -> pickFile(createFile, "MotriLog-" + DateUtils.today() + ".zip"));
        // Some file apps give a zip a general type, so those types can be chosen too.
        b.btnImport.setOnClickListener(v -> pickFile(openFile,
                new String[]{ZIP, "application/x-zip-compressed", "application/octet-stream"}));
        if (savedInstanceState != null && savedInstanceState.getString(STATE_BACKUP) != null) {
            confirmRestore(Uri.parse(savedInstanceState.getString(STATE_BACKUP)));
        }
        b.btnTutorial.setOnClickListener(v -> startActivity(new android.content.Intent(this, OnboardingActivity.class)));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_BACKUP, chosenBackup != null ? chosenBackup.toString() : null);
    }

    private void showOdometerDay() {
        b.etOdometerDay.setText(String.valueOf(prefs.getInt(KEY_ODOMETER_DAY, DEFAULT_ODOMETER_DAY)));
    }

    /** "ar", "en" or "" (follow the phone's language). */
    private static String currentLanguage() {
        LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
        if (locales.isEmpty() || locales.get(0) == null) return "";
        return locales.get(0).getLanguage();
    }

    private void save() {
        long day = Format.parseLong(b.etOdometerDay.getText());
        if (day < 1 || day > 28) {
            b.tilOdometerDay.setError(getString(R.string.error_day));
            return;
        }
        prefs.edit().putInt(KEY_ODOMETER_DAY, (int) day).apply();

        String lang;
        int checked = b.radioLanguage.getCheckedRadioButtonId();
        if (checked == R.id.rbArabic) lang = "ar";
        else if (checked == R.id.rbEnglish) lang = "en";
        else lang = "";

        finish();
        if (!lang.equals(currentLanguage())) {
            // AppCompat stores the choice and recreates the open screens in the new language.
            AppCompatDelegate.setApplicationLocales(lang.isEmpty()
                    ? LocaleListCompat.getEmptyLocaleList()
                    : LocaleListCompat.forLanguageTags(lang));
        }
    }

    // ------------------------------------------------------------------ backup

    /** Opens the system file picker to create or choose a file. */
    private <T> void pickFile(ActivityResultLauncher<T> picker, T input) {
        try {
            picker.launch(input);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.error_no_app, Toast.LENGTH_SHORT).show();
        }
    }

    private void saveBackup(Uri target) {
        Context app = getApplicationContext();
        runBackup(() -> {
            try {
                Backup.save(app, target);
                return R.string.backup_saved;
            } catch (IOException | RuntimeException e) { // the storage app may throw anything
                return R.string.error_backup_save;
            }
        });
    }

    /** What the chosen file contains, or why it cannot be used. */
    private static class ChosenFile {
        Backup.Summary summary;
        int error;
    }

    /** Shows what the file contains and asks before it replaces the current data. */
    private void confirmRestore(Uri source) {
        chosenBackup = source;
        setBackupButtonsEnabled(false);
        Context app = getApplicationContext();
        loadInBackground(() -> {
            ChosenFile file = new ChosenFile();
            try {
                file.summary = Backup.describe(app, source);
            } catch (IOException | RuntimeException e) {
                file.error = restoreError(e);
            }
            return file;
        }, file -> {
            setBackupButtonsEnabled(true);
            if (file.summary == null) {
                chosenBackup = null;
                showResult(file.error);
                return;
            }
            Backup.Summary s = file.summary;
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.backup_restore_title)
                    .setMessage(getString(R.string.backup_restore_message, DateUtils.display(s.createdOn),
                            s.vehicles, s.records, s.fuelEntries, s.reminders))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.backup_restore_confirm, (dialog, button) -> restoreBackup(source))
                    .setOnDismissListener(dialog -> chosenBackup = null)
                    .show();
        });
    }

    private void restoreBackup(Uri source) {
        Context app = getApplicationContext();
        runBackup(() -> {
            try {
                Backup.restore(app, source);
                return R.string.backup_restored;
            } catch (IOException | RuntimeException e) {
                return restoreError(e);
            }
        });
    }

    private static int restoreError(Exception e) {
        if (e instanceof Backup.NewerVersionException) return R.string.error_backup_newer;
        boolean damaged = e instanceof Backup.InvalidException || e instanceof ZipException || e instanceof EOFException;
        return damaged ? R.string.error_backup_file : R.string.error_backup_restore;
    }

    /** Runs on the database thread, then tells the user how it went, even if this screen was closed. */
    private void runBackup(Supplier<Integer> work) {
        Context app = getApplicationContext();
        setBackupButtonsEnabled(false);
        loadInBackground(() -> {
            int message = work.get();
            AppExecutors.main(() -> {
                if (isFinishing() || isDestroyed()) Toast.makeText(app, message, Toast.LENGTH_LONG).show();
            });
            return message;
        }, message -> {
            setBackupButtonsEnabled(true);
            showOdometerDay();
            showResult(message);
        });
    }

    private void showResult(int message) {
        if (message == R.string.backup_saved || message == R.string.backup_restored) {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        } else {
            new MaterialAlertDialogBuilder(this).setMessage(message).setPositiveButton(R.string.ok, null).show();
        }
    }

    private void setBackupButtonsEnabled(boolean enabled) {
        b.btnExport.setEnabled(enabled);
        b.btnImport.setEnabled(enabled);
    }
}
