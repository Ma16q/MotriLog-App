package com.motrilog.app.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.motrilog.app.R;
import com.motrilog.app.data.FuelStats;
import com.motrilog.app.databinding.ItemFuelBinding;
import com.motrilog.app.model.FuelEntry;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Fill-ups of one vehicle, each with the consumption of the tank it ended. */
public class FuelAdapter extends RecyclerView.Adapter<FuelAdapter.Holder> {

    private final List<FuelEntry> entries = new ArrayList<>();
    private final Consumer<FuelEntry> onClick;
    private FuelStats stats;

    public FuelAdapter(Consumer<FuelEntry> onClick) {
        this.onClick = onClick;
    }

    public void setItems(List<FuelEntry> items, FuelStats stats) {
        this.stats = stats;
        entries.clear();
        entries.addAll(items);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemFuelBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Context c = h.itemView.getContext();
        FuelEntry f = entries.get(position);
        String liters = Format.liters(c, f.liters);
        h.b.tvLiters.setText(f.fuelType != null ? liters + "  •  " + f.fuelType : liters); // "42.9 L • 95"
        h.b.tvCost.setText(Format.money(c, f.cost));
        h.b.tvDateOdometer.setText(DateUtils.display(f.fillDate) + "  •  " + Format.km(c, f.odometer));

        // The first full tank has nothing before it to measure from, so it shows no label.
        double kmPerLiter = stats.ofEntry(f);
        String label = null;
        if (!f.fullTank) label = c.getString(R.string.partial_fill);
        else if (kmPerLiter > 0) label = Format.kmPerLiter(c, kmPerLiter);
        h.b.tvConsumption.setText(label);
        h.b.tvConsumption.setVisibility(label == null ? View.GONE : View.VISIBLE);
        h.itemView.setOnClickListener(x -> onClick.accept(f));
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemFuelBinding b;

        Holder(ItemFuelBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
