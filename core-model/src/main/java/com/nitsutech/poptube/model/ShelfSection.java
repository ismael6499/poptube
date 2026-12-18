package com.nitsutech.poptube.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a horizontal shelf row in the YouTube TV Home, Music, or Subscriptions grid.
 */
public class ShelfSection implements Serializable {

    private String title;
    private String browseId;
    private boolean squareCards;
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
        return squareCards;
    }

    public void setSquareCards(boolean squareCards) {
        this.squareCards = squareCards;
    }

    public List<MediaItem> getItems() {
        return items;
    }

    public void setItems(List<MediaItem> items) {
        this.items = items == null ? new ArrayList<>() : new ArrayList<>(items);
    }
}
