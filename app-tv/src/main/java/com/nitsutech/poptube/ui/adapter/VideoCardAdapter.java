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
import com.nitsutech.poptube.model.MediaItem;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays 16:9 video cards or 1:1 square music cards with YouTube TV focus scaling.
 */
public class VideoCardAdapter extends RecyclerView.Adapter<VideoCardAdapter.CardViewHolder> {

    public interface OnMediaClickListener {
        void onMediaClick(MediaItem item);
    }

    private final List<MediaItem> items = new ArrayList<>();
    private final boolean squareCards;
    private final OnMediaClickListener listener;

    public VideoCardAdapter(boolean squareCards, OnMediaClickListener listener) {
        this.squareCards = squareCards;
        this.listener = listener;
    }

    public void submitList(List<MediaItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layoutId = squareCards ? R.layout.item_square_card : R.layout.item_video_card;
        View view = LayoutInflater.from(parent.getContext()).inflate(layoutId, parent, false);
        return new CardViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
        MediaItem item = items.get(position);
        holder.title.setText(item.getTitle() != null ? item.getTitle() : "");
        holder.subtitle.setText(buildSubtitle(item));

        if (holder.durationBadge != null) {
            if (item.isLive()) {
                holder.durationBadge.setVisibility(View.VISIBLE);
                holder.durationBadge.setText(R.string.badge_live);
                holder.durationBadge.setBackgroundResource(R.drawable.bg_badge_live);
            } else if (item.getDurationText() != null && !item.getDurationText().isEmpty()) {
                holder.durationBadge.setVisibility(View.VISIBLE);
                holder.durationBadge.setText(item.getDurationText());
                holder.durationBadge.setBackgroundResource(R.drawable.bg_badge_duration);
            } else {
                holder.durationBadge.setVisibility(View.GONE);
            }
        }

        Glide.with(holder.thumbnail)
                .load(item.getThumbnailUrl())
                .centerCrop()
                .into(holder.thumbnail);

        holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
            float scale = hasFocus ? 1.05f : 1.0f;
            v.animate().scaleX(scale).scaleY(scale).setDuration(120).start();
        });

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onMediaClick(item);
            }
        });
    }

    private static String buildSubtitle(MediaItem item) {
        StringBuilder sb = new StringBuilder();
        if (item.getChannelName() != null && !item.getChannelName().isEmpty()) {
            sb.append(item.getChannelName());
        }
        if (item.getViewCountText() != null && !item.getViewCountText().isEmpty()) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(item.getViewCountText());
        }
        return sb.toString();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class CardViewHolder extends RecyclerView.ViewHolder {
        final ImageView thumbnail;
        final TextView durationBadge;
        final TextView title;
        final TextView subtitle;

        CardViewHolder(@NonNull View itemView) {
            super(itemView);
            this.thumbnail = itemView.findViewById(R.id.cardThumbnail);
            this.durationBadge = itemView.findViewById(R.id.cardDurationBadge);
            this.title = itemView.findViewById(R.id.cardTitle);
            this.subtitle = itemView.findViewById(R.id.cardSubtitle);
        }
    }
}
