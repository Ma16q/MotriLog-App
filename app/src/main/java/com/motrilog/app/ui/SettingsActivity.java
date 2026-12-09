package com.motrilog.app.ui;

import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.motrilog.app.R;
import com.motrilog.app.databinding.ActivitySettingsBinding;
import com.motrilog.app.util.Format;

/** App language and the day of the month for the odometer reminder. */
public class SettingsActivity extends BaseActivity {

    public static final String PREFS = "motrilog_prefs";
    public static final String KEY_ODOMETER_DAY = "odometer_day";
    public static final int DEFAULT_ODOMETER_DAY = 1;

    private ActivitySettingsBinding b;
    private SharedPreferences prefs;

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

        b.etOdometerDay.setText(String.valueOf(prefs.getInt(KEY_ODOMETER_DAY, DEFAULT_ODOMETER_DAY)));
        b.btnSave.setOnClickListener(v -> save());
        b.btnTutorial.setOnClickListener(v -> startActivity(new android.content.Intent(this, OnboardingActivity.class)));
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
}
