package com.motrilog.app.ui;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.motrilog.app.databinding.ItemRecordBinding;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.util.DateUtils;
import com.motrilog.app.util.Format;
import com.motrilog.app.util.ServiceTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Maintenance history list of one vehicle. */
public class RecordAdapter extends RecyclerView.Adapter<RecordAdapter.Holder> {

    private final List<MaintenanceRecord> records = new ArrayList<>();
    private final Consumer<MaintenanceRecord> onClick;

    public RecordAdapter(Consumer<MaintenanceRecord> onClick) {
        this.onClick = onClick;
    }

    public void setItems(List<MaintenanceRecord> items) {
        records.clear();
        records.addAll(items);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemRecordBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Context c = h.itemView.getContext();
        MaintenanceRecord r = records.get(position);
        h.b.tvServiceType.setText(ServiceTypes.label(c, r.serviceType));
        h.b.tvCost.setText(Format.money(c, r.cost));
        String dateOdo = DateUtils.display(r.serviceDate);
        if (r.odometer > 0) dateOdo += "  •  " + Format.km(c, r.odometer);
        h.b.tvDateOdometer.setText(dateOdo);
        h.b.tvWorkshop.setText(r.workshopName);
        h.b.tvWorkshop.setVisibility(TextUtils.isEmpty(r.workshopName) ? View.GONE : View.VISIBLE);
        h.b.tvReceipt.setVisibility(TextUtils.isEmpty(r.receiptPhotoPath) ? View.GONE : View.VISIBLE);
        h.itemView.setOnClickListener(x -> onClick.accept(r));
    }

    @Override
    public int getItemCount() {
        return records.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemRecordBinding b;

        Holder(ItemRecordBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
