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
import com.motrilog.app.util.Format;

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
        h.b.tvVehicleName.setText(v.displayName());
        h.b.tvPlate.setText(v.plateNumber);
        long estimated = row.stats.estimatedOdometer();
        h.b.tvOdometer.setText(estimated > v.currentOdometer
                ? c.getString(R.string.odometer_estimated_today, Format.km(c, estimated))
                : Format.km(c, v.currentOdometer));
        h.b.tvNextReminder.setText(row.nextText);
        if (row.percent >= 0) {
            h.b.progressNext.setVisibility(View.VISIBLE);
            h.b.progressNext.setProgressCompat(row.percent, false);
            h.b.progressNext.setIndicatorColor(ContextCompat.getColor(c, StatusColors.color(row.status)));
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
