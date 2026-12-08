package com.motrilog.app.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.motrilog.app.R;
import com.motrilog.app.databinding.ItemReminderBinding;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.reminder.ReminderLogic;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reminders list with status colour, on/off switch and a "Done" button. */
public class ReminderAdapter extends RecyclerView.Adapter<ReminderAdapter.Holder> {

    public interface Listener {
        void onClick(Reminder r);

        void onActiveChanged(Reminder r, boolean active);

        void onDone(Reminder r);
    }

    private final List<Reminder> reminders = new ArrayList<>();
    private Map<Long, Double> avgKmByVehicle;
    private final Listener listener;

    public ReminderAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<Reminder> items, Map<Long, Double> avgKmByVehicle) {
        reminders.clear();
        reminders.addAll(items);
        this.avgKmByVehicle = avgKmByVehicle;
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
        double avg = avgKmByVehicle.getOrDefault(r.vehicleId, 0.0);
        LocalDate due = ReminderLogic.dueDate(r, avg);

        h.b.tvTitle.setText(ReminderLogic.label(c, r));
        h.b.tvVehicle.setText(r.vehicleName);
        h.b.tvDue.setText(ReminderLogic.describeDue(c, r, avg));

        int textRes;
        int colorRes;
        if (!r.active) {
            textRes = R.string.status_off;
            colorRes = R.color.status_off;
        } else {
            switch (ReminderLogic.status(r, due)) {
                case ReminderLogic.STATUS_OVERDUE:
                    textRes = R.string.status_overdue;
                    colorRes = R.color.status_overdue;
                    break;
                case ReminderLogic.STATUS_SOON:
                    textRes = R.string.status_soon;
                    colorRes = R.color.status_soon;
                    break;
                case ReminderLogic.STATUS_OK:
                    textRes = R.string.status_ok;
                    colorRes = R.color.status_ok;
                    break;
                default:
                    textRes = R.string.status_unknown;
                    colorRes = R.color.status_off;
            }
        }
        h.b.tvStatus.setText(textRes);
        h.b.tvStatus.setTextColor(ContextCompat.getColor(c, colorRes));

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
