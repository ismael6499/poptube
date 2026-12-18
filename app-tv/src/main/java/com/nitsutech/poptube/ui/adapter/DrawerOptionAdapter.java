package com.nitsutech.poptube.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nitsutech.poptube.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter for selectable items inside the player's right-side drawer (Quality, Speed, Captions, Chapters).
 */
public class DrawerOptionAdapter extends RecyclerView.Adapter<DrawerOptionAdapter.OptionViewHolder> {

    public static class OptionItem {
        public final String label;
        public final boolean active;
        public final Object payload;

        public OptionItem(String label, boolean active, Object payload) {
            this.label = label;
            this.active = active;
            this.payload = payload;
        }
    }

    public interface OnOptionClickListener {
        void onOptionClick(OptionItem item);
    }

    private final List<OptionItem> items = new ArrayList<>();
    private final OnOptionClickListener listener;

    public DrawerOptionAdapter(OnOptionClickListener listener) {
        this.listener = listener;
    }

    public void submitList(List<OptionItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public OptionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_drawer_option, parent, false);
        return new OptionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull OptionViewHolder holder, int position) {
        OptionItem item = items.get(position);
        holder.label.setText(item.label);
        holder.activeBadge.setVisibility(item.active ? View.VISIBLE : View.GONE);
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onOptionClick(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class OptionViewHolder extends RecyclerView.ViewHolder {
        final TextView label;
        final ImageView activeBadge;

        OptionViewHolder(@NonNull View itemView) {
            super(itemView);
            this.label = itemView.findViewById(R.id.optionLabel);
            this.activeBadge = itemView.findViewById(R.id.optionActiveBadge);
        }
    }
}
