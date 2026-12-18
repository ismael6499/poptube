package com.nitsutech.poptube.ui.adapter;

import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nitsutech.poptube.R;
import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.ShelfSection;

import java.util.ArrayList;
import java.util.List;

/**
 * Vertical list adapter rendering horizontal YouTube TV shelves with distinct card styles.
 */
public class ShelfAdapter extends RecyclerView.Adapter<ShelfAdapter.ShelfViewHolder> {

    private final List<ShelfSection> shelves = new ArrayList<>();
    private final VideoCardAdapter.OnMediaClickListener mediaClickListener;
    private VideoCardAdapter.OnMediaLongClickListener mediaLongClickListener;
    private final RecyclerView.RecycledViewPool sharedCardPool = new RecyclerView.RecycledViewPool();
    private float cardScaleFactor = 1.0f;
    private float textScaleFactor = 1.0f;
    private String activePlayingVideoId = "";

    public ShelfAdapter(VideoCardAdapter.OnMediaClickListener mediaClickListener) {
        this.mediaClickListener = mediaClickListener;
        this.sharedCardPool.setMaxRecycledViews(VideoCardAdapter.VIEW_TYPE_LANDSCAPE, 32);
        this.sharedCardPool.setMaxRecycledViews(VideoCardAdapter.VIEW_TYPE_SQUARE, 24);
        this.sharedCardPool.setMaxRecycledViews(VideoCardAdapter.VIEW_TYPE_SHORTS_VERTICAL, 20);
        this.sharedCardPool.setMaxRecycledViews(VideoCardAdapter.VIEW_TYPE_CHANNEL_CIRCLE, 16);
        this.sharedCardPool.setMaxRecycledViews(VideoCardAdapter.VIEW_TYPE_TOPIC_CHIP, 12);
        this.sharedCardPool.setMaxRecycledViews(VideoCardAdapter.VIEW_TYPE_REFRESH_FOOTER, 4);
    }

    public void setOnMediaLongClickListener(VideoCardAdapter.OnMediaLongClickListener listener) {
        this.mediaLongClickListener = listener;
    }

    public void setScaleFactors(float cardScaleFactor, float textScaleFactor) {
        if (Math.abs(this.cardScaleFactor - cardScaleFactor) > 0.01f
                || Math.abs(this.textScaleFactor - textScaleFactor) > 0.01f) {
            this.cardScaleFactor = cardScaleFactor;
            this.textScaleFactor = textScaleFactor;
            notifyDataSetChanged();
        }
    }

    public void setActivePlayingVideoId(String videoId) {
        String normalized = videoId == null ? "" : videoId;
        if (!normalized.equals(this.activePlayingVideoId)) {
            this.activePlayingVideoId = normalized;
            notifyDataSetChanged();
        }
    }

    public void submitList(List<ShelfSection> newShelves) {
        shelves.clear();
        if (newShelves != null) {
            shelves.addAll(newShelves);
        }
        notifyDataSetChanged();
    }

    /**
     * Merges full Home shelves onto a fast initial batch without disturbing rows currently
     * visible or focused by the user: existing rows only append new unseen cards to the right,
     * and additional shelves are appended smoothly below.
     */
    public void mergeIncrementalShelves(List<ShelfSection> finalShelves, RecyclerView hostVerticalRecycler) {
        if (finalShelves == null || finalShelves.isEmpty()) {
            return;
        }
        if (shelves.isEmpty()) {
            submitList(finalShelves);
            return;
        }
        java.util.Set<String> existingTitles = new java.util.HashSet<>();
        for (int i = 0; i < shelves.size(); i++) {
            ShelfSection cur = shelves.get(i);
            String t = cur.getTitle() != null ? cur.getTitle().trim().toLowerCase(java.util.Locale.ROOT) : "";
            if (!t.isEmpty()) {
                existingTitles.add(t);
            }
            for (ShelfSection candidate : finalShelves) {
                String ct = candidate.getTitle() != null ? candidate.getTitle().trim().toLowerCase(java.util.Locale.ROOT) : "";
                if (!t.isEmpty() && t.equals(ct) && cur.getCardStyle() == candidate.getCardStyle()) {
                    java.util.Set<String> seenIds = new java.util.HashSet<>();
                    for (MediaItem m : cur.getItems()) {
                        if (m.getVideoId() != null) {
                            seenIds.add(m.getVideoId());
                        }
                    }
                    List<MediaItem> extras = new ArrayList<>();
                    for (MediaItem m : candidate.getItems()) {
                        if (m.getVideoId() != null && seenIds.add(m.getVideoId())) {
                            extras.add(m);
                        }
                    }
                    if (!extras.isEmpty()) {
                        cur.getItems().addAll(extras);
                        RecyclerView.ViewHolder vh = hostVerticalRecycler != null
                                ? hostVerticalRecycler.findViewHolderForAdapterPosition(i) : null;
                        if (vh instanceof ShelfViewHolder) {
                            RecyclerView.Adapter<?> rowAdapter = ((ShelfViewHolder) vh).recyclerView.getAdapter();
                            if (rowAdapter instanceof VideoCardAdapter) {
                                ((VideoCardAdapter) rowAdapter).appendItems(extras);
                            }
                        }
                    }
                    break;
                }
            }
        }

        int insertStart = shelves.size();
        List<ShelfSection> toAppend = new ArrayList<>();
        for (ShelfSection candidate : finalShelves) {
            String ct = candidate.getTitle() != null ? candidate.getTitle().trim().toLowerCase(java.util.Locale.ROOT) : "";
            if (ct.isEmpty() || !existingTitles.contains(ct)) {
                toAppend.add(candidate);
            }
        }
        if (!toAppend.isEmpty()) {
            shelves.addAll(toAppend);
            notifyItemRangeInserted(insertStart, toAppend.size());
        }
    }

    public List<ShelfSection> getShelvesSnapshot() {
        return new ArrayList<>(shelves);
    }

    @NonNull
    @Override
    public ShelfViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shelf, parent, false);
        return new ShelfViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ShelfViewHolder holder, int position) {
        ShelfSection section = shelves.get(position);
        String title = section.getTitle();
        boolean hasTitle = title != null && !title.trim().isEmpty();
        if (!hasTitle) {
            holder.headerRow.setVisibility(View.GONE);
            holder.musicLogo.setVisibility(View.GONE);
            if (holder.queueIcon != null) {
                holder.queueIcon.setVisibility(View.GONE);
            }
        } else {
            holder.headerRow.setVisibility(View.VISIBLE);
            holder.title.setText(title);
            holder.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * textScaleFactor);
            holder.musicLogo.setVisibility(section.isShowMusicLogo() ? View.VISIBLE : View.GONE);
            if (holder.queueIcon != null) {
                holder.queueIcon.setVisibility(section.isQueueStyle() ? View.VISIBLE : View.GONE);
            }
        }
        if (section.isQueueStyle()) {
            holder.itemView.setBackgroundResource(R.drawable.bg_shelf_queue);
            int padTop = Math.round(12f * holder.itemView.getResources().getDisplayMetrics().density);
            holder.itemView.setPadding(0, padTop, 0, 0);
        } else {
            holder.itemView.setBackground(null);
            holder.itemView.setPadding(0, 0, 0, 0);
        }

        if (!(holder.recyclerView.getLayoutManager() instanceof SmoothShelfLayoutManager)) {
            SmoothShelfLayoutManager lm = new SmoothShelfLayoutManager(
                    holder.itemView.getContext(), RecyclerView.HORIZONTAL, false);
            lm.setInitialPrefetchItemCount(8);
            holder.recyclerView.setLayoutManager(lm);
            holder.recyclerView.setRecycledViewPool(sharedCardPool);
            holder.recyclerView.setItemViewCacheSize(12);
            holder.recyclerView.setHasFixedSize(true);
            holder.recyclerView.setItemAnimator(null);
        }

        ShelfSection.CardStyle targetStyle = section.getCardStyle();
        RecyclerView.Adapter<?> existing = holder.recyclerView.getAdapter();
        VideoCardAdapter cardAdapter;
        boolean reuse = existing instanceof VideoCardAdapter
                && ((VideoCardAdapter) existing).getCardStyle() == targetStyle;
        if (reuse) {
            cardAdapter = (VideoCardAdapter) existing;
            cardAdapter.setOnMediaLongClickListener(mediaLongClickListener);
            cardAdapter.setScaleFactors(cardScaleFactor, textScaleFactor);
            cardAdapter.setActivePlayingVideoId(activePlayingVideoId);
            if (!hasSameItems(cardAdapter.getItemsSnapshot(), section.getItems())) {
                cardAdapter.submitList(section.getItems());
            }
        } else {
            cardAdapter = new VideoCardAdapter(targetStyle, mediaClickListener);
            cardAdapter.setOnMediaLongClickListener(mediaLongClickListener);
            cardAdapter.setScaleFactors(cardScaleFactor, textScaleFactor);
            cardAdapter.setActivePlayingVideoId(activePlayingVideoId);
            cardAdapter.submitList(section.getItems());
            holder.recyclerView.setAdapter(cardAdapter);
        }

        VideoCardAdapter.preloadThumbnails(
                holder.itemView.getContext(),
                section.getItems(),
                targetStyle,
                cardScaleFactor,
                0,
                10);
    }

    private static boolean hasSameItems(List<MediaItem> current, List<MediaItem> incoming) {
        if (incoming == null || current.size() != incoming.size()) {
            return false;
        }
        for (int i = 0; i < current.size(); i++) {
            String a = current.get(i).getVideoId();
            String b = incoming.get(i).getVideoId();
            if (a == null ? b != null : !a.equals(b)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int getItemCount() {
        return shelves.size();
    }

    static class ShelfViewHolder extends RecyclerView.ViewHolder {
        final View headerRow;
        final ImageView queueIcon;
        final ImageView musicLogo;
        final TextView title;
        final RecyclerView recyclerView;

        ShelfViewHolder(@NonNull View itemView) {
            super(itemView);
            this.headerRow = itemView.findViewById(R.id.shelfHeaderRow);
            this.queueIcon = itemView.findViewById(R.id.shelfQueueIcon);
            this.musicLogo = itemView.findViewById(R.id.shelfMusicLogo);
            this.title = itemView.findViewById(R.id.shelfTitle);
            this.recyclerView = itemView.findViewById(R.id.shelfCardsRecycler);
        }
    }
}
