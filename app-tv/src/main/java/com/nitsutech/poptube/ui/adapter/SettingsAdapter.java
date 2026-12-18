package com.nitsutech.poptube.ui.adapter;

import android.content.Context;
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
 * TV Settings row adapter preserving stable IDs, DiffUtil updates, and inline action buttons
 * for managing player OSD button order, zone, and visibility.
 */
public class SettingsAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public enum RowAction {
        CLICK,
        MOVE_UP,
        MOVE_DOWN,
        TOGGLE_ZONE,
        TOGGLE_VISIBILITY
    }

    public static class SettingRow {
        public final String id;
        public final String title;
        public final String description;
        public final String valueText;
        public final boolean isPlayerButtonRow;
        public final String buttonZone;
        public final boolean buttonVisible;
        public final boolean canMoveUp;
        public final boolean canMoveDown;

        public SettingRow(String id, String title, String description, String valueText) {
            this(id, title, description, valueText, false, "", true, false, false);
        }

        private SettingRow(
                String id,
                String title,
                String description,
                String valueText,
                boolean isPlayerButtonRow,
                String buttonZone,
                boolean buttonVisible,
                boolean canMoveUp,
                boolean canMoveDown
        ) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.valueText = valueText;
            this.isPlayerButtonRow = isPlayerButtonRow;
            this.buttonZone = buttonZone;
            this.buttonVisible = buttonVisible;
            this.canMoveUp = canMoveUp;
            this.canMoveDown = canMoveDown;
        }

        public static SettingRow playerButton(
                String id,
                String title,
                String zoneBadge,
                String buttonZone,
                boolean buttonVisible,
                boolean canMoveUp,
                boolean canMoveDown
        ) {
            return new SettingRow(
                    id, title, "", zoneBadge, true, buttonZone, buttonVisible, canMoveUp, canMoveDown);
        }
    }

    public interface OnSettingActionListener {
        void onSettingAction(SettingRow row, RowAction action, int clickedChildId);
    }

    private static final int VIEW_TYPE_STANDARD = 0;
    private static final int VIEW_TYPE_PLAYER_BUTTON = 1;

    private final List<SettingRow> rows = new ArrayList<>();
    private final OnSettingActionListener listener;

    public SettingsAdapter(OnSettingActionListener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).isPlayerButtonRow ? VIEW_TYPE_PLAYER_BUTTON : VIEW_TYPE_STANDARD;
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
                return o.isPlayerButtonRow == n.isPlayerButtonRow
                        && o.title.equals(n.title)
                        && o.description.equals(n.description)
                        && o.valueText.equals(n.valueText)
                        && o.buttonZone.equals(n.buttonZone)
                        && o.buttonVisible == n.buttonVisible
                        && o.canMoveUp == n.canMoveUp
                        && o.canMoveDown == n.canMoveDown;
            }
        });
        rows.clear();
        rows.addAll(next);
        diff.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_PLAYER_BUTTON) {
            View view = inflater.inflate(R.layout.item_player_button_row, parent, false);
            return new PlayerButtonViewHolder(view);
        }
        View view = inflater.inflate(R.layout.item_setting_row, parent, false);
        return new SettingViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder rawHolder, int position) {
        SettingRow row = rows.get(position);
        if (rawHolder instanceof PlayerButtonViewHolder) {
            bindPlayerButtonRow((PlayerButtonViewHolder) rawHolder, row);
            return;
        }
        SettingViewHolder holder = (SettingViewHolder) rawHolder;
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
                listener.onSettingAction(rows.get(pos), RowAction.CLICK, View.NO_ID);
            }
        });
    }

    private void bindPlayerButtonRow(PlayerButtonViewHolder holder, SettingRow row) {
        Context ctx = holder.itemView.getContext();
        holder.title.setText(row.title);
        holder.title.setAlpha(row.buttonVisible ? 1.0f : 0.55f);
        holder.badge.setText(row.valueText);
        holder.badge.setAlpha(row.buttonVisible ? 1.0f : 0.65f);

        holder.btnUp.setAlpha(row.canMoveUp ? 1.0f : 0.35f);
        holder.btnDown.setAlpha(row.canMoveDown ? 1.0f : 0.35f);
        boolean showZoneBtn = row.id != null && !row.id.startsWith("ctx_action_");
        holder.btnZone.setVisibility(showZoneBtn ? View.VISIBLE : View.GONE);
        holder.btnZone.setText("left".equals(row.buttonZone)
                ? ctx.getString(R.string.pbtn_btn_left)
                : ctx.getString(R.string.pbtn_btn_right));
        holder.btnZone.setAlpha(row.buttonVisible ? 1.0f : 0.55f);
        holder.btnVisibility.setText(row.buttonVisible
                ? ctx.getString(R.string.pbtn_btn_shown)
                : ctx.getString(R.string.pbtn_btn_hidden));

        holder.btnUp.setOnClickListener(v -> dispatchAction(holder, RowAction.MOVE_UP, R.id.btnPbtnUp));
        holder.btnDown.setOnClickListener(v -> dispatchAction(holder, RowAction.MOVE_DOWN, R.id.btnPbtnDown));
        holder.btnZone.setOnClickListener(v -> dispatchAction(holder, RowAction.TOGGLE_ZONE, R.id.btnPbtnZone));
        holder.btnVisibility.setOnClickListener(
                v -> dispatchAction(holder, RowAction.TOGGLE_VISIBILITY, R.id.btnPbtnVisibility));
    }

    private void dispatchAction(RecyclerView.ViewHolder holder, RowAction action, int childId) {
        int pos = holder.getBindingAdapterPosition();
        if (pos != RecyclerView.NO_POSITION && listener != null) {
            listener.onSettingAction(rows.get(pos), action, childId);
        }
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

    static class PlayerButtonViewHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView badge;
        final TextView btnUp;
        final TextView btnDown;
        final TextView btnZone;
        final TextView btnVisibility;

        PlayerButtonViewHolder(@NonNull View itemView) {
            super(itemView);
            this.title = itemView.findViewById(R.id.pbtnTitle);
            this.badge = itemView.findViewById(R.id.pbtnBadge);
            this.btnUp = itemView.findViewById(R.id.btnPbtnUp);
            this.btnDown = itemView.findViewById(R.id.btnPbtnDown);
            this.btnZone = itemView.findViewById(R.id.btnPbtnZone);
            this.btnVisibility = itemView.findViewById(R.id.btnPbtnVisibility);
        }
    }
}
