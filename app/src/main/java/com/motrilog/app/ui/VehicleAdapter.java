package com.motrilog.app.ui;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.motrilog.app.databinding.ItemVehicleBinding;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.util.Format;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Vehicle cards on the dashboard. */
public class VehicleAdapter extends RecyclerView.Adapter<VehicleAdapter.Holder> {

    private final List<Vehicle> vehicles = new ArrayList<>();
    private final List<String> nextReminders = new ArrayList<>();
    private final Consumer<Vehicle> onClick;

    public VehicleAdapter(Consumer<Vehicle> onClick) {
        this.onClick = onClick;
    }

    public void setItems(List<Vehicle> items, List<String> nextReminderTexts) {
        vehicles.clear();
        vehicles.addAll(items);
        nextReminders.clear();
        nextReminders.addAll(nextReminderTexts);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemVehicleBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Vehicle v = vehicles.get(position);
        h.b.tvVehicleName.setText(v.displayName());
        h.b.tvPlate.setText(v.plateNumber);
        h.b.tvOdometer.setText(Format.km(h.itemView.getContext(), v.currentOdometer));
        h.b.tvNextReminder.setText(nextReminders.get(position));
        h.itemView.setOnClickListener(x -> onClick.accept(v));
    }

    @Override
    public int getItemCount() {
        return vehicles.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemVehicleBinding b;

        Holder(ItemVehicleBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
