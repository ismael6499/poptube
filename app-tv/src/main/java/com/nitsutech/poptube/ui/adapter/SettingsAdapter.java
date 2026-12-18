package com.nitsutech.poptube.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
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

    public int findPositionById(String id) {
        if (id == null) {
            return -1;
        }
        for (int i = 0; i < rows.size(); i++) {
            if (id.equals(rows.get(i).id)) {
                return i;
            }
        }
        return -1;
    }

    public void submitList(List<SettingRow> newRows) {
        final List<SettingRow> next = newRows == null ? new ArrayList<>() : new ArrayList<>(newRows);
        if (rows.isEmpty()) {
            rows.addAll(next);
            notifyDataSetChanged();
            return;
        }
        final List<SettingRow> old = new ArrayList<>(rows);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return old.size();
            }

            @Override
            public int getNewListSize() {
                return next.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                return old.get(oldItemPosition).id.equals(next.get(newItemPosition).id);
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                SettingRow o = old.get(oldItemPosition);
                SettingRow n = next.get(newItemPosition);
                return o.title.equals(n.title)
                        && o.description.equals(n.description)
                        && o.valueText.equals(n.valueText);
            }
        });
        rows.clear();
        rows.addAll(next);
        diff.dispatchUpdatesTo(this);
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
