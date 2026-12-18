package com.nitsutech.poptube.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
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
    private boolean fillGridWidth = false;
    private final OnMediaClickListener listener;
    private float cardScaleFactor = 1.0f;
    private float textScaleFactor = 1.0f;

    public VideoCardAdapter(boolean squareCards, OnMediaClickListener listener) {
        this.squareCards = squareCards;
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        MediaItem item = items.get(position);
        String vid = item.getVideoId();
        if (vid != null && !vid.isEmpty()) {
            return (vid.hashCode() * 31L) + position;
        }
        return position;
    }

    public boolean isSquareCards() {
        return squareCards;
    }

    public void setFillGridWidth(boolean fillGridWidth) {
        this.fillGridWidth = fillGridWidth;
    }

    public void setScaleFactors(float cardScaleFactor, float textScaleFactor) {
        this.cardScaleFactor = cardScaleFactor;
        this.textScaleFactor = textScaleFactor;
    }

    public void submitList(List<MediaItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    public List<MediaItem> getItemsSnapshot() {
        return new ArrayList<>(items);
    }

    public void appendItems(List<MediaItem> moreItems) {
        if (moreItems == null || moreItems.isEmpty()) {
            return;
        }
        int start = items.size();
        items.addAll(moreItems);
        notifyItemRangeInserted(start, moreItems.size());
    }

    @NonNull
    @Override
    public CardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layoutId = squareCards ? R.layout.item_square_card : R.layout.item_video_card;
        View view = LayoutInflater.from(parent.getContext()).inflate(layoutId, parent, false);
        CardViewHolder holder = new CardViewHolder(view);
        if (fillGridWidth) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            if (lp != null) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                int gapPx = Math.round(10 * parent.getResources().getDisplayMetrics().density);
                lp.setMarginEnd(gapPx);
                lp.bottomMargin = Math.round(14 * parent.getResources().getDisplayMetrics().density);
                view.setLayoutParams(lp);
            }
        } else if (Math.abs(cardScaleFactor - 1.0f) > 0.01f) {
            ViewGroup.LayoutParams cardLp = view.getLayoutParams();
            if (cardLp != null && cardLp.width > 0) {
                cardLp.width = Math.round(cardLp.width * cardScaleFactor);
                view.setLayoutParams(cardLp);
            }
            ViewGroup.LayoutParams thumbLp = holder.thumbnail.getLayoutParams();
            if (thumbLp != null) {
                if (thumbLp.width > 0) {
                    thumbLp.width = Math.round(thumbLp.width * cardScaleFactor);
                }
                if (thumbLp.height > 0) {
                    thumbLp.height = Math.round(thumbLp.height * cardScaleFactor);
                }
                holder.thumbnail.setLayoutParams(thumbLp);
            }
        }
        if (Math.abs(textScaleFactor - 1.0f) > 0.01f) {
            holder.title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f * textScaleFactor);
            holder.subtitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f * textScaleFactor);
        }
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
        MediaItem item = items.get(position);
        holder.title.setText(item.getTitle() != null ? item.getTitle() : "");
        holder.subtitle.setText(buildSubtitle(holder, item));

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
        
        if (holder.shortsBadge != null) {
            holder.shortsBadge.setVisibility(item.isShortForm() ? View.VISIBLE : View.GONE);
        }

        Glide.with(holder.thumbnail)
                .load(item.getThumbnailUrl())
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .dontAnimate()
                .centerCrop()
                .into(holder.thumbnail);

        holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
            float scale = hasFocus ? 1.08f : 1.0f;
            float z = hasFocus ? 10f : 0f;
            v.animate().scaleX(scale).scaleY(scale).translationZ(z).setDuration(120).start();
            
            // Highlight text slightly more if needed
            if (hasFocus) {
                holder.title.setTextColor(v.getContext().getResources().getColor(R.color.yt_focus_border));
                int boundPos = holder.getBindingAdapterPosition();
                if (boundPos >= 0) {
                    preloadRange(v.getContext(), boundPos + 1, 10);
                }
            } else {
                holder.title.setTextColor(v.getContext().getResources().getColor(R.color.yt_text_primary));
            }
        });

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onMediaClick(item);
            }
        });
    }

    private static CharSequence buildSubtitle(CardViewHolder holder, MediaItem item) {
        String channel = item.getChannelName() != null ? item.getChannelName() : "";
        String meta = item.getViewCountText() != null ? item.getViewCountText() : "";
        if (channel.isEmpty() || meta.isEmpty()) {
            return channel.isEmpty() ? meta : channel;
        }
        android.text.TextPaint paint = holder.subtitle.getPaint();
        float density = holder.itemView.getResources().getDisplayMetrics().density;
        int widthPx = holder.subtitle.getWidth();
        if (widthPx <= 0) {
            ViewGroup.LayoutParams lp = holder.itemView.getLayoutParams();
            int cardPx = lp != null && lp.width > 0 ? lp.width : Math.round(220f * density);
            widthPx = cardPx - Math.round(8f * density);
        }
        String tail = " \u00B7 " + meta;
        float avail = widthPx - paint.measureText(tail);
        if (avail < paint.measureText("\u2026") * 2) {
            return meta;
        }
        CharSequence shown = android.text.TextUtils.ellipsize(
                channel, paint, avail, android.text.TextUtils.TruncateAt.END);
        return shown.toString() + tail;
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

    public void preloadRange(Context context, int startIndex, int count) {
        preloadThumbnails(context, items, squareCards, cardScaleFactor, startIndex, count);
    }

    public static void preloadThumbnails(
            Context context,
            List<MediaItem> sourceItems,
            boolean squareCards,
            float scaleFactor,
            int startIndex,
            int count
    ) {
        if (context == null || sourceItems == null || sourceItems.isEmpty() || count <= 0) {
            return;
        }
        float density = context.getResources().getDisplayMetrics().density;
        int wPx = Math.round((squareCards ? 168f : 236f) * scaleFactor * density);
        int hPx = Math.round((squareCards ? 168f : 132f) * scaleFactor * density);
        int end = Math.min(sourceItems.size(), Math.max(0, startIndex) + count);
        for (int i = Math.max(0, startIndex); i < end; i++) {
            String url = sourceItems.get(i).getThumbnailUrl();
            if (url != null && !url.isEmpty()) {
                Glide.with(context.getApplicationContext())
                        .load(url)
                        .diskCacheStrategy(DiskCacheStrategy.ALL)
                        .centerCrop()
                        .preload(wPx, hPx);
            }
        }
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
        final ImageView shortsBadge;

        CardViewHolder(@NonNull View itemView) {
            super(itemView);
            this.thumbnail = itemView.findViewById(R.id.cardThumbnail);
            this.durationBadge = itemView.findViewById(R.id.cardDurationBadge);
            this.title = itemView.findViewById(R.id.cardTitle);
            this.subtitle = itemView.findViewById(R.id.cardSubtitle);
            this.shortsBadge = itemView.findViewById(R.id.cardShortsBadge);
        }
    }
}
