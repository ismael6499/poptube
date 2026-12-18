package com.nitsutech.poptube.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nitsutech.poptube.R;

import java.util.ArrayList;
import java.util.List;

/**
 * TV Settings row adapter preserving stable IDs and in-place updates so D-Pad focus stays put on click.
 */
public class SettingsAdapter extends RecyclerView.Adapter<SettingsAdapter.SettingViewHolder> {

    public static class SettingRow {
        public final String id;
        public final String title;
        public final String description;
        public final String valueText;

        public SettingRow(String id, String title, String description, String valueText) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.valueText = valueText;
        }
    }

    public interface OnSettingClickListener {
        void onSettingClick(SettingRow row);
    }

    private final List<SettingRow> rows = new ArrayList<>();
    private final OnSettingClickListener listener;

    public SettingsAdapter(OnSettingClickListener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return rows.get(position).id.hashCode();
    }

    public void submitList(List<SettingRow> newRows) {
        if (newRows != null && newRows.size() == rows.size() && !rows.isEmpty()) {
            boolean sameOrder = true;
            for (int i = 0; i < rows.size(); i++) {
                if (!rows.get(i).id.equals(newRows.get(i).id)) {
                    sameOrder = false;
                    break;
                }
            }
            if (sameOrder) {
                for (int i = 0; i < rows.size(); i++) {
                    SettingRow oldRow = rows.get(i);
                    SettingRow nextRow = newRows.get(i);
                    if (!oldRow.valueText.equals(nextRow.valueText) || !oldRow.title.equals(nextRow.title)) {
                        rows.set(i, nextRow);
                        notifyItemChanged(i);
                    }
                }
                return;
            }
        }
        rows.clear();
        if (newRows != null) {
            rows.addAll(newRows);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public SettingViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_setting_row, parent, false);
        return new SettingViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SettingViewHolder holder, int position) {
        SettingRow row = rows.get(position);
        holder.title.setText(row.title);
        if (row.description == null || row.description.isEmpty()) {
            holder.desc.setVisibility(View.GONE);
        } else {
            holder.desc.setVisibility(View.VISIBLE);
            holder.desc.setText(row.description);
        }
        if (row.valueText == null || row.valueText.trim().isEmpty()) {
            holder.value.setVisibility(View.GONE);
        } else {
            holder.value.setVisibility(View.VISIBLE);
            holder.value.setText(row.valueText);
        }
        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onSettingClick(rows.get(pos));
            }
        });
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class SettingViewHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView desc;
        final TextView value;

        SettingViewHolder(@NonNull View itemView) {
            super(itemView);
            this.title = itemView.findViewById(R.id.settingTitle);
            this.desc = itemView.findViewById(R.id.settingDesc);
            this.value = itemView.findViewById(R.id.settingValue);
        }
    }
}
