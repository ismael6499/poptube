package com.nitsutech.poptube.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a horizontal shelf row in the YouTube TV Home, Music, or Subscriptions grid.
 */
public class ShelfSection implements Serializable {

    public enum CardStyle {
        LANDSCAPE,
        SQUARE,
        SHORTS_VERTICAL,
        CHANNEL_CIRCLE,
        TOPIC_CHIPS,
        REFRESH_FOOTER
    }

    private String title;
    private String browseId;
    private boolean squareCards;
    private CardStyle cardStyle = CardStyle.LANDSCAPE;
    private boolean showMusicLogo;
    private boolean queueStyle;
    private boolean extendable = true;
    private List<MediaItem> items = new ArrayList<>();

    public ShelfSection() {
    }

    public ShelfSection(String title, List<MediaItem> items) {
        this.title = title;
        if (items != null) {
            this.items = new ArrayList<>(items);
        }
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getBrowseId() {
        return browseId;
    }

    public void setBrowseId(String browseId) {
        this.browseId = browseId;
    }

    public boolean isSquareCards() {
        return squareCards || cardStyle == CardStyle.SQUARE;
    }

    public void setSquareCards(boolean squareCards) {
        this.squareCards = squareCards;
        if (squareCards) {
            this.cardStyle = CardStyle.SQUARE;
        } else if (this.cardStyle == CardStyle.SQUARE) {
            this.cardStyle = CardStyle.LANDSCAPE;
        }
    }

    public CardStyle getCardStyle() {
        return cardStyle;
    }

    public void setCardStyle(CardStyle cardStyle) {
        this.cardStyle = cardStyle == null ? CardStyle.LANDSCAPE : cardStyle;
        this.squareCards = (this.cardStyle == CardStyle.SQUARE);
    }

    public boolean isShowMusicLogo() {
        return showMusicLogo;
    }

    public void setShowMusicLogo(boolean showMusicLogo) {
        this.showMusicLogo = showMusicLogo;
    }

    public boolean isQueueStyle() {
        return queueStyle;
    }

    public void setQueueStyle(boolean queueStyle) {
        this.queueStyle = queueStyle;
    }

    public boolean isExtendable() {
        return extendable;
    }

    public void setExtendable(boolean extendable) {
        this.extendable = extendable;
    }

    public List<MediaItem> getItems() {
        return items;
    }

    public void setItems(List<MediaItem> items) {
        this.items = items == null ? new ArrayList<>() : new ArrayList<>(items);
    }
}
