package com.nitsutech.poptube.ui.adapter;

import android.content.Context;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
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
import com.nitsutech.poptube.model.ShelfSection;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Displays YouTube TV cards across multiple styles: 16:9 landscape videos, 1:1 music squares,
 * 9:16 portrait Shorts, circular channel avatars, topic search chips, and Home refresh actions.
 */
public class VideoCardAdapter extends RecyclerView.Adapter<VideoCardAdapter.CardViewHolder> {

    public static final int VIEW_TYPE_LANDSCAPE = 0;
    public static final int VIEW_TYPE_SQUARE = 1;
    public static final int VIEW_TYPE_SHORTS_VERTICAL = 2;
    public static final int VIEW_TYPE_CHANNEL_CIRCLE = 3;
    public static final int VIEW_TYPE_TOPIC_CHIP = 4;
    public static final int VIEW_TYPE_REFRESH_FOOTER = 5;

    public interface OnMediaClickListener {
        void onMediaClick(MediaItem item);
    }

    public interface OnMediaLongClickListener {
        boolean onMediaLongClick(MediaItem item);
    }

    private final List<MediaItem> items = new ArrayList<>();
    private final ShelfSection.CardStyle cardStyle;
    private boolean fillGridWidth = false;
    private final OnMediaClickListener listener;
    private OnMediaLongClickListener longClickListener;
    private float cardScaleFactor = 1.0f;
    private float textScaleFactor = 1.0f;
    private String activePlayingVideoId = "";
    private int highestPreloadedIndex = -1;

    public VideoCardAdapter(boolean squareCards, OnMediaClickListener listener) {
        this(squareCards ? ShelfSection.CardStyle.SQUARE : ShelfSection.CardStyle.LANDSCAPE, listener);
    }

    public VideoCardAdapter(ShelfSection.CardStyle cardStyle, OnMediaClickListener listener) {
        this.cardStyle = cardStyle != null ? cardStyle : ShelfSection.CardStyle.LANDSCAPE;
        this.listener = listener;
        setHasStableIds(true);
    }

    public void setOnMediaLongClickListener(OnMediaLongClickListener longClickListener) {
        this.longClickListener = longClickListener;
    }

    public ShelfSection.CardStyle getCardStyle() {
        return cardStyle;
    }

    public boolean isSquareCards() {
        return cardStyle == ShelfSection.CardStyle.SQUARE;
    }

    @Override
    public int getItemViewType(int position) {
        MediaItem item = items.get(position);
        MediaItem.CardKind kind = item.getCardKind();
        if (kind == MediaItem.CardKind.CHANNEL || cardStyle == ShelfSection.CardStyle.CHANNEL_CIRCLE) {
            return VIEW_TYPE_CHANNEL_CIRCLE;
        }
        if (kind == MediaItem.CardKind.TOPIC_SEARCH || cardStyle == ShelfSection.CardStyle.TOPIC_CHIPS) {
            return VIEW_TYPE_TOPIC_CHIP;
        }
        if (kind == MediaItem.CardKind.REFRESH_HOME || cardStyle == ShelfSection.CardStyle.REFRESH_FOOTER) {
            return VIEW_TYPE_REFRESH_FOOTER;
        }
        if (cardStyle == ShelfSection.CardStyle.SHORTS_VERTICAL) {
            return VIEW_TYPE_SHORTS_VERTICAL;
        }
        if (cardStyle == ShelfSection.CardStyle.SQUARE) {
            return VIEW_TYPE_SQUARE;
        }
        return VIEW_TYPE_LANDSCAPE;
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

    public void setFillGridWidth(boolean fillGridWidth) {
        this.fillGridWidth = fillGridWidth;
    }

    public void setScaleFactors(float cardScaleFactor, float textScaleFactor) {
        this.cardScaleFactor = cardScaleFactor;
        this.textScaleFactor = textScaleFactor;
    }

    public void setActivePlayingVideoId(String videoId) {
        String normalized = videoId == null ? "" : videoId;
        if (!normalized.equals(this.activePlayingVideoId)) {
            this.activePlayingVideoId = normalized;
            notifyDataSetChanged();
        }
    }

    public void submitList(List<MediaItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        highestPreloadedIndex = -1;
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
        int layoutId;
        switch (viewType) {
            case VIEW_TYPE_SQUARE:
                layoutId = R.layout.item_square_card;
                break;
            case VIEW_TYPE_SHORTS_VERTICAL:
                layoutId = R.layout.item_short_card;
                break;
            case VIEW_TYPE_CHANNEL_CIRCLE:
                layoutId = R.layout.item_channel_card;
                break;
            case VIEW_TYPE_TOPIC_CHIP:
                layoutId = R.layout.item_topic_card;
                break;
            case VIEW_TYPE_REFRESH_FOOTER:
                layoutId = R.layout.item_refresh_card;
                break;
            case VIEW_TYPE_LANDSCAPE:
            default:
                layoutId = R.layout.item_video_card;
                break;
        }

        View view = LayoutInflater.from(parent.getContext()).inflate(layoutId, parent, false);
        CardViewHolder holder = new CardViewHolder(view);

        if (fillGridWidth && (viewType == VIEW_TYPE_LANDSCAPE || viewType == VIEW_TYPE_SQUARE)) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            if (lp != null) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                int gapPx = Math.round(10 * parent.getResources().getDisplayMetrics().density);
                lp.setMarginEnd(gapPx);
                lp.bottomMargin = Math.round(14 * parent.getResources().getDisplayMetrics().density);
                view.setLayoutParams(lp);
            }
        } else if (Math.abs(cardScaleFactor - 1.0f) > 0.01f
                && viewType != VIEW_TYPE_TOPIC_CHIP && viewType != VIEW_TYPE_REFRESH_FOOTER) {
            ViewGroup.LayoutParams cardLp = view.getLayoutParams();
            if (cardLp != null && cardLp.width > 0) {
                cardLp.width = Math.round(cardLp.width * cardScaleFactor);
                view.setLayoutParams(cardLp);
            }
            if (holder.thumbnail != null) {
                View frame = holder.thumbnail;
                while (frame.getParent() instanceof View && frame.getParent() != view) {
                    frame = (View) frame.getParent();
                }
                ViewGroup.LayoutParams frameLp = frame != holder.thumbnail ? frame.getLayoutParams() : null;
                if (frameLp != null) {
                    if (frameLp.height > 0) {
                        frameLp.height = Math.round(frameLp.height * cardScaleFactor);
                    }
                    if (frameLp.width > 0) {
                        frameLp.width = Math.round(frameLp.width * cardScaleFactor);
                    }
                    frame.setLayoutParams(frameLp);
                }
            }
        }

        if (Math.abs(textScaleFactor - 1.0f) > 0.01f) {
            if (holder.title != null) {
                holder.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * textScaleFactor);
            }
            if (holder.subtitle != null) {
                holder.subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * textScaleFactor);
            }
        }
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
        MediaItem item = items.get(position);
        int viewType = getItemViewType(position);

        if (viewType == VIEW_TYPE_REFRESH_FOOTER) {
            holder.title.setText(R.string.home_refresh_title);
            holder.subtitle.setText(R.string.home_refresh_subtitle);
        } else if (viewType == VIEW_TYPE_TOPIC_CHIP) {
            holder.title.setText(item.getTitle() != null ? item.getTitle() : "");
            holder.subtitle.setText(R.string.explore_topic_hint);
        } else if (viewType == VIEW_TYPE_CHANNEL_CIRCLE) {
            String chTitle = (item.getChannelName() != null && !item.getChannelName().isEmpty())
                    ? item.getChannelName()
                    : (item.getTitle() != null ? item.getTitle() : "");
            holder.title.setText(chTitle);
            holder.subtitle.setText(R.string.label_channel);
            if (holder.thumbnail != null) {
                String avatarUrl = (item.getChannelAvatarUrl() != null && !item.getChannelAvatarUrl().isEmpty())
                        ? item.getChannelAvatarUrl() : item.getThumbnailUrl();
                Glide.with(holder.thumbnail)
                        .load(avatarUrl)
                        .placeholder(R.drawable.ic_account)
                        .error(R.drawable.ic_account)
                        .diskCacheStrategy(DiskCacheStrategy.ALL)
                        .dontAnimate()
                        .circleCrop()
                        .into(holder.thumbnail);
            }
        } else {
            holder.title.setText(item.getTitle() != null ? item.getTitle() : "");
            holder.subtitle.setText(buildSubtitle(holder, item));

            boolean isPlaylist = item.getCardKind() == MediaItem.CardKind.PLAYLIST;
            if (holder.playlistBadge != null) {
                if (isPlaylist) {
                    holder.playlistBadge.setVisibility(View.VISIBLE);
                    if (holder.playlistCount != null) {
                        String cnt = item.getPlaylistCountText() != null && !item.getPlaylistCountText().isEmpty()
                                ? item.getPlaylistCountText()
                                : holder.itemView.getContext().getString(R.string.label_playlist);
                        holder.playlistCount.setText(cnt);
                    }
                } else {
                    holder.playlistBadge.setVisibility(View.GONE);
                }
            }

            if (holder.durationBadge != null) {
                if (isPlaylist) {
                    holder.durationBadge.setVisibility(View.GONE);
                } else if (item.isLive()) {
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
                holder.shortsBadge.setVisibility(
                        (!isPlaylist && (item.isShortForm() || viewType == VIEW_TYPE_SHORTS_VERTICAL))
                                ? View.VISIBLE : View.GONE);
            }

            if (holder.newBadge != null) {
                boolean showNew = !isPlaylist && !item.isLive()
                        && (item.isShortForm() || viewType == VIEW_TYPE_SHORTS_VERTICAL)
                        && isRecentWithin24Hours(item.getPublishedTimeText());
                holder.newBadge.setVisibility(showNew ? View.VISIBLE : View.GONE);
            }

            bindWatchProgress(holder, item, isPlaylist);

            if (holder.playingBorder != null) {
                boolean isPlayingCard = !isPlaylist
                        && activePlayingVideoId != null
                        && !activePlayingVideoId.isEmpty()
                        && activePlayingVideoId.equals(item.getVideoId());
                holder.playingBorder.setVisibility(isPlayingCard ? View.VISIBLE : View.GONE);
            }

            if (holder.thumbnail != null) {
                Glide.with(holder.thumbnail)
                        .load(item.getThumbnailUrl())
                        .diskCacheStrategy(DiskCacheStrategy.ALL)
                        .dontAnimate()
                        .centerCrop()
                        .into(holder.thumbnail);
            }
        }

        holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
            float scale = hasFocus ? (viewType == VIEW_TYPE_REFRESH_FOOTER ? 1.04f : 1.08f) : 1.0f;
            float z = hasFocus ? 10f : 0f;
            v.animate().scaleX(scale).scaleY(scale).translationZ(z).setDuration(120).start();

            if (holder.title != null) {
                holder.title.setTextColor(v.getContext().getResources().getColor(
                        hasFocus ? R.color.yt_focus_border : R.color.yt_text_primary));
            }
            if (hasFocus) {
                int boundPos = holder.getBindingAdapterPosition();
                if (boundPos >= 0) {
                    preloadRange(v.getContext(), boundPos + 1, 10);
                }
            }
        });

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onMediaClick(item);
            }
        });

        holder.itemView.setOnLongClickListener(v -> longClickListener != null && longClickListener.onMediaLongClick(item));
    }

    private static void bindWatchProgress(CardViewHolder holder, MediaItem item, boolean isPlaylist) {
        if (holder.watchProgressBg == null || holder.watchProgressFill == null) {
            return;
        }
        if (isPlaylist || item.isLive() || item.getVideoId() == null) {
            holder.watchProgressBg.setVisibility(View.GONE);
            return;
        }
        float fraction = com.nitsutech.poptube.storage.HistoryRepository.getCachedWatchProgressFraction(item.getVideoId());
        if (fraction <= 0.01f) {
            holder.watchProgressBg.setVisibility(View.GONE);
            return;
        }
        holder.watchProgressBg.setVisibility(View.VISIBLE);
        holder.watchProgressBg.post(() -> {
            int trackW = holder.watchProgressBg.getWidth();
            if (trackW > 0) {
                ViewGroup.LayoutParams lp = holder.watchProgressFill.getLayoutParams();
                int targetW = fraction >= 0.99f ? trackW : Math.max(4, Math.round(trackW * fraction));
                if (lp.width != targetW) {
                    lp.width = targetW;
                    holder.watchProgressFill.setLayoutParams(lp);
                }
            }
        });
    }

    private static boolean isRecentWithin24Hours(String raw) {
        if (raw == null) return false;
        String s = raw.trim();
        if (s.isEmpty()) return false;
        if (s.length() >= 19 && s.charAt(4) == '-' && s.charAt(10) == 'T') {
            try {
                long epochMs = Instant.parse(s).toEpochMilli();
                long diffMs = System.currentTimeMillis() - epochMs;
                return diffMs >= 0L && diffMs <= 86_400_000L;
            } catch (Exception ignored) {
                return false;
            }
        }
        String lower = s.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("hour") || lower.contains("hora")
                || lower.contains("minute") || lower.contains("minuto")
                || lower.contains("second") || lower.contains("segundo")
                || lower.contains("just now") || lower.contains("ahora")
                || lower.endsWith("m ago") || lower.endsWith("h ago");
    }

    private static CharSequence buildSubtitle(CardViewHolder holder, MediaItem item) {
        String channel = item.getChannelName() != null ? item.getChannelName().trim() : "";
        String meta = buildMetaTail(item);
        if (channel.isEmpty() || meta.isEmpty()) {
            return channel.isEmpty() ? meta : channel;
        }
        TextPaint paint = holder.subtitle.getPaint();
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
        CharSequence shown = TextUtils.ellipsize(channel, paint, avail, TextUtils.TruncateAt.END);
        return shown.toString() + tail;
    }

    private static String buildMetaTail(MediaItem item) {
        if (item.getCardKind() == MediaItem.CardKind.PLAYLIST) {
            return item.getPlaylistCountText() != null ? item.getPlaylistCountText().trim() : "";
        }
        String views = item.getViewCountText() != null ? item.getViewCountText().trim() : "";
        if ("0 views".equalsIgnoreCase(views) || "0 vistas".equalsIgnoreCase(views)) {
            views = "";
        }
        String age = formatRelativePublished(item.getPublishedTimeText());
        if (!views.isEmpty() && !age.isEmpty() && !views.contains("\u00B7")) {
            return views + " \u00B7 " + age;
        }
        if (!views.isEmpty()) {
            return views;
        }
        return age;
    }

    private static String formatRelativePublished(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        // Convert YouTube Data API ISO-8601 timestamps (e.g. 2025-11-28T14:20:00Z) to compact relative age
        if (s.length() >= 19 && s.charAt(4) == '-' && s.charAt(10) == 'T') {
            try {
                long epochMs = Instant.parse(s).toEpochMilli();
                long diffSec = Math.max(0L, (System.currentTimeMillis() - epochMs) / 1000L);
                if (diffSec < 3600L) {
                    return Math.max(1L, diffSec / 60L) + "m ago";
                }
                if (diffSec < 86400L) {
                    return (diffSec / 3600L) + "h ago";
                }
                long days = diffSec / 86400L;
                if (days < 14L) {
                    return days + "d ago";
                }
                if (days < 60L) {
                    return (days / 7L) + "w ago";
                }
                if (days < 365L) {
                    return (days / 30L) + "mo ago";
                }
                return (days / 365L) + "y ago";
            } catch (Exception ignored) {
                return "";
            }
        }
        return s;
    }

    public void preloadRange(Context context, int startIndex, int count) {
        int effectiveStart = Math.max(startIndex, highestPreloadedIndex + 1);
        int targetEnd = Math.min(items.size(), startIndex + count);
        if (effectiveStart >= targetEnd) {
            return;
        }
        highestPreloadedIndex = targetEnd - 1;
        preloadThumbnails(context, items, cardStyle, cardScaleFactor, effectiveStart, targetEnd - effectiveStart);
    }

    public static void preloadThumbnails(
            Context context,
            List<MediaItem> sourceItems,
            boolean squareCards,
            float scaleFactor,
            int startIndex,
            int count
    ) {
        preloadThumbnails(context, sourceItems,
                squareCards ? ShelfSection.CardStyle.SQUARE : ShelfSection.CardStyle.LANDSCAPE,
                scaleFactor, startIndex, count);
    }

    public static void preloadThumbnails(
            Context context,
            List<MediaItem> sourceItems,
            ShelfSection.CardStyle style,
            float scaleFactor,
            int startIndex,
            int count
    ) {
        if (context == null || sourceItems == null || sourceItems.isEmpty() || count <= 0) {
            return;
        }
        if (style == ShelfSection.CardStyle.TOPIC_CHIPS || style == ShelfSection.CardStyle.REFRESH_FOOTER) {
            return;
        }
        float density = context.getResources().getDisplayMetrics().density;
        int wPx;
        int hPx;
        if (style == ShelfSection.CardStyle.SHORTS_VERTICAL) {
            wPx = Math.round(148f * scaleFactor * density);
            hPx = Math.round(236f * scaleFactor * density);
        } else if (style == ShelfSection.CardStyle.CHANNEL_CIRCLE) {
            wPx = Math.round(116f * scaleFactor * density);
            hPx = wPx;
        } else if (style == ShelfSection.CardStyle.SQUARE) {
            wPx = Math.round(168f * scaleFactor * density);
            hPx = wPx;
        } else {
            wPx = Math.round(236f * scaleFactor * density);
            hPx = Math.round(132f * scaleFactor * density);
        }
        int end = Math.min(sourceItems.size(), Math.max(0, startIndex) + count);
        for (int i = Math.max(0, startIndex); i < end; i++) {
            MediaItem m = sourceItems.get(i);
            String url = (style == ShelfSection.CardStyle.CHANNEL_CIRCLE
                    && m.getChannelAvatarUrl() != null && !m.getChannelAvatarUrl().isEmpty())
                    ? m.getChannelAvatarUrl()
                    : m.getThumbnailUrl();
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
        final TextView newBadge;
        final View playlistBadge;
        final TextView playlistCount;
        final View watchProgressBg;
        final View watchProgressFill;
        final View playingBorder;

        CardViewHolder(@NonNull View itemView) {
            super(itemView);
            this.thumbnail = itemView.findViewById(R.id.cardThumbnail);
            this.durationBadge = itemView.findViewById(R.id.cardDurationBadge);
            this.title = itemView.findViewById(R.id.cardTitle);
            this.subtitle = itemView.findViewById(R.id.cardSubtitle);
            this.shortsBadge = itemView.findViewById(R.id.cardShortsBadge);
            this.newBadge = itemView.findViewById(R.id.cardNewBadge);
            this.playlistBadge = itemView.findViewById(R.id.cardPlaylistBadge);
            this.playlistCount = itemView.findViewById(R.id.cardPlaylistCount);
            this.watchProgressBg = itemView.findViewById(R.id.cardWatchProgressBg);
            this.watchProgressFill = itemView.findViewById(R.id.cardWatchProgressFill);
            this.playingBorder = itemView.findViewById(R.id.cardPlayingBorder);
        }
    }
}
