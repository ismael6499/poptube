package com.nitsutech.poptube.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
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
        public final String imageUrl;

        public OptionItem(String label, boolean active, Object payload) {
            this(label, active, payload, null);
        }

        public OptionItem(String label, boolean active, Object payload, String imageUrl) {
            this.label = label;
            this.active = active;
            this.payload = payload;
            this.imageUrl = imageUrl;
        }
    }

    public interface OnOptionClickListener {
        void onOptionClick(OptionItem item);
    }

    public interface OnOptionLongClickListener {
        boolean onOptionLongClick(OptionItem item);
    }

    private final List<OptionItem> items = new ArrayList<>();
    private final OnOptionClickListener listener;
    private OnOptionLongClickListener longClickListener;

    public DrawerOptionAdapter(OnOptionClickListener listener) {
        this.listener = listener;
    }

    public void setOnOptionLongClickListener(OnOptionLongClickListener longClickListener) {
        this.longClickListener = longClickListener;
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
        if (item.imageUrl != null && !item.imageUrl.trim().isEmpty()) {
            holder.image.setVisibility(View.VISIBLE);
            Glide.with(holder.image.getContext())
                    .load(item.imageUrl)
                    .into(holder.image);
        } else {
            Glide.with(holder.image.getContext()).clear(holder.image);
            holder.image.setImageDrawable(null);
            holder.image.setVisibility(View.GONE);
        }
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onOptionClick(item);
            }
        });
        holder.itemView.setOnLongClickListener(v ->
                longClickListener != null && longClickListener.onOptionLongClick(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class OptionViewHolder extends RecyclerView.ViewHolder {
        final TextView label;
        final ImageView image;
        final ImageView activeBadge;

        OptionViewHolder(@NonNull View itemView) {
            super(itemView);
            this.label = itemView.findViewById(R.id.optionLabel);
            this.image = itemView.findViewById(R.id.optionImage);
            this.activeBadge = itemView.findViewById(R.id.optionActiveBadge);
        }
    }
}
