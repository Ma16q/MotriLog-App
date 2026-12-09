package com.motrilog.app.util;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;

import com.motrilog.app.R;
import com.motrilog.app.databinding.ViewOdometerInputBinding;

/**
 * Odometer field with a "km / thousand km" switch. Drivers often think in thousands
 * ("105 thousand"), so they can type 105, pick "thousand", and see "= 105,000 km" below.
 */
public class OdometerInput {

    private final ViewOdometerInputBinding v;
    private final Context c;

    public OdometerInput(ViewOdometerInputBinding v, int hintRes) {
        this.v = v;
        this.c = v.getRoot().getContext();
        v.tilOdometer.setHint(hintRes);
        v.etOdometer.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                v.tilOdometer.setError(null);
                updateHelper();
            }
        });
        v.toggleUnit.addOnButtonCheckedListener((group, id, checked) -> {
            if (checked) updateHelper();
        });
    }

    /**
     * Shows +1,000 / +5,000 / +10,000 buttons that add to the value in the field,
     * for updating an odometer that already has a reading.
     */
    public void enableQuickAdd() {
        v.quickAdd.setVisibility(android.view.View.VISIBLE);
        v.chipAdd1000.setOnClickListener(x -> add(1_000));
        v.chipAdd5000.setOnClickListener(x -> add(5_000));
        v.chipAdd10000.setOnClickListener(x -> add(10_000));
    }

    private void add(long km) {
        setKm(getKm() + km);
        v.etOdometer.setSelection(v.etOdometer.length());
    }

    public boolean isThousands() {
        return v.toggleUnit.getCheckedButtonId() == R.id.btnUnitThousand;
    }

    /** The value in km, whichever unit was picked. 0 when empty. */
    public long getKm() {
        double d = Format.parseDouble(v.etOdometer.getText());
        return Math.round(isThousands() ? d * 1000 : d);
    }

    public boolean isEmpty() {
        return v.etOdometer.getText() == null || v.etOdometer.getText().toString().trim().isEmpty();
    }

    public void setKm(long km) {
        v.toggleUnit.check(R.id.btnUnitKm);
        v.etOdometer.setText(km > 0 ? String.valueOf(km) : "");
        updateHelper();
    }

    public void setError(CharSequence error) {
        v.tilOdometer.setError(error);
    }

    private void updateHelper() {
        long km = getKm();
        v.tilOdometer.setHelperText(km > 0 ? c.getString(R.string.odometer_equals, Format.km(c, km)) : null);
    }
}
