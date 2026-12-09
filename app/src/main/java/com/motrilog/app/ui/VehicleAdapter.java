package com.motrilog.app.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.motrilog.app.R;
import com.motrilog.app.data.DrivingStats;
import com.motrilog.app.databinding.ItemVehicleBinding;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.util.CarCatalog;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.LogoLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Vehicle cards on the dashboard, with a progress bar for the next service. */
public class VehicleAdapter extends RecyclerView.Adapter<VehicleAdapter.Holder> {

    /** One card: the vehicle and its next reminder. */
    public static class Row {
        final Vehicle vehicle;
        final DrivingStats stats;
        String nextText;
        int percent = -1;
        int status;

        Row(Vehicle vehicle, DrivingStats stats) {
            this.vehicle = vehicle;
            this.stats = stats;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final Consumer<Vehicle> onClick;

    public VehicleAdapter(Consumer<Vehicle> onClick) {
        this.onClick = onClick;
    }

    public void setItems(List<Row> items) {
        rows.clear();
        rows.addAll(items);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemVehicleBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Context c = h.itemView.getContext();
        Row row = rows.get(position);
        Vehicle v = row.vehicle;
        h.b.tvVehicleName.setText(CarCatalog.vehicleName(c, v.make, v.model, 0));
        // Make badge: a licensed logo file if the team added one, else the make's initials.
        int logo = CarCatalog.logoRes(c, v.make);
        String initials = CarCatalog.initials(v.make);
        h.b.imgMake.setVisibility(logo != 0 ? View.VISIBLE : View.GONE);
        if (logo != 0) h.b.imgMake.setImageResource(logo);
        h.b.tvMonogram.setVisibility(logo == 0 && !initials.isEmpty() ? View.VISIBLE : View.GONE);
        h.b.tvMonogram.setText(initials);
        h.b.imgCar.setVisibility(logo == 0 && initials.isEmpty() ? View.VISIBLE : View.GONE);
        h.b.avatar.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(c, logo != 0 ? R.color.logo_ground : R.color.amber_100)));
        // No bundled logo: fetch it (once, then cached) and swap it in when it arrives.
        if (logo == 0) {
            h.b.imgMake.setTag(v.make);
            LogoLoader.load(c, v.make, bmp -> {
                if (!v.make.equals(h.b.imgMake.getTag())) return; // the row was reused meanwhile
                h.b.imgMake.setImageBitmap(bmp);
                h.b.imgMake.setVisibility(View.VISIBLE);
                h.b.tvMonogram.setVisibility(View.GONE);
                h.b.imgCar.setVisibility(View.GONE);
                h.b.avatar.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(c, R.color.logo_ground)));
            });
        }
        h.b.tvPlate.setText(v.plateNumber);
        h.b.tvPlate.setVisibility(v.plateNumber == null || v.plateNumber.isEmpty() ? View.GONE : View.VISIBLE);
        long estimated = row.stats.estimatedOdometer();
        String odo = estimated > v.currentOdometer
                ? c.getString(R.string.odometer_estimated_today, Format.km(c, estimated))
                : Format.km(c, v.currentOdometer);
        h.b.tvOdometer.setText(v.year > 0 ? v.year + "  •  " + odo : odo);
        h.b.tvNextReminder.setText(row.nextText);
        int statusColor = ContextCompat.getColor(c, row.percent >= 0 || row.status > 0
                ? StatusColors.fill(row.status) : R.color.status_off_fill);
        h.b.viewStatusDot.setBackgroundTintList(android.content.res.ColorStateList.valueOf(statusColor));
        if (row.percent >= 0) {
            h.b.progressNext.setVisibility(View.VISIBLE);
            h.b.progressNext.setProgressCompat(row.percent, false);
            h.b.progressNext.setIndicatorColor(statusColor);
        } else {
            h.b.progressNext.setVisibility(View.GONE);
        }
        h.itemView.setOnClickListener(x -> onClick.accept(v));
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemVehicleBinding b;

        Holder(ItemVehicleBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
