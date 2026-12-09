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
import com.motrilog.app.databinding.ItemReminderBinding;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.reminder.ReminderLogic;
import com.motrilog.app.util.CarCatalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reminders list with status, progress of the interval, on/off switch and a "Done" button. */
public class ReminderAdapter extends RecyclerView.Adapter<ReminderAdapter.Holder> {

    public interface Listener {
        void onClick(Reminder r);

        void onActiveChanged(Reminder r, boolean active);

        void onDone(Reminder r);
    }

    private final List<Reminder> reminders = new ArrayList<>();
    private Map<Long, DrivingStats> statsByVehicle;
    private final Listener listener;

    public ReminderAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<Reminder> items, Map<Long, DrivingStats> statsByVehicle) {
        reminders.clear();
        reminders.addAll(items);
        this.statsByVehicle = statsByVehicle;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemReminderBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Context c = h.itemView.getContext();
        Reminder r = reminders.get(position);
        DrivingStats s = statsByVehicle.get(r.vehicleId);

        h.b.tvTitle.setText(ReminderLogic.label(c, r));
        h.b.tvVehicle.setText(CarCatalog.vehicleName(c, r.vehicleMake, r.vehicleModel, 0));
        h.b.tvDue.setText(ReminderLogic.describeDue(c, r, s));

        int status = r.active ? ReminderLogic.status(r, s) : -1;
        int colorRes = r.active ? StatusColors.color(status) : R.color.status_off;
        h.b.tvStatus.setText(r.active ? StatusColors.label(status) : R.string.status_off);
        int color = ContextCompat.getColor(c, colorRes);
        h.b.tvStatus.setTextColor(color);
        h.b.tvStatus.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils.setAlphaComponent(color, 28)));
        int fill = ContextCompat.getColor(c, r.active ? StatusColors.fill(status) : R.color.status_off_fill);
        h.b.viewStrip.setBackgroundColor(fill);

        int percent = r.active ? ReminderLogic.percentUsed(r, s) : -1;
        if (percent >= 0) {
            h.b.progressInterval.setVisibility(View.VISIBLE);
            h.b.tvPercent.setVisibility(View.VISIBLE);
            h.b.progressInterval.setProgressCompat(percent, false);
            h.b.progressInterval.setIndicatorColor(fill);
            h.b.tvPercent.setText(c.getString(R.string.percent_used, percent));
        } else {
            h.b.progressInterval.setVisibility(View.GONE);
            h.b.tvPercent.setVisibility(View.GONE);
        }

        h.b.switchActive.setOnCheckedChangeListener(null);
        h.b.switchActive.setChecked(r.active);
        h.b.switchActive.setOnCheckedChangeListener((v, checked) -> listener.onActiveChanged(r, checked));
        h.b.btnDone.setVisibility(r.active ? View.VISIBLE : View.GONE);
        h.b.btnDone.setOnClickListener(v -> listener.onDone(r));
        h.itemView.setOnClickListener(v -> listener.onClick(r));
    }

    @Override
    public int getItemCount() {
        return reminders.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemReminderBinding b;

        Holder(ItemReminderBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
