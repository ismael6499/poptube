package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Represents a YouTube or local user playlist.
 */
public class PlaylistSummary implements Serializable {

    private String playlistId;
    private String title;
    private String itemCountText;
    private String thumbnailUrl;

    public PlaylistSummary() {
    }

    public PlaylistSummary(String playlistId, String title, String itemCountText, String thumbnailUrl) {
        this.playlistId = playlistId;
        this.title = title;
        this.itemCountText = itemCountText;
        this.thumbnailUrl = thumbnailUrl;
    }

    public String getPlaylistId() {
        return playlistId;
    }

    public void setPlaylistId(String playlistId) {
        this.playlistId = playlistId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getItemCountText() {
        return itemCountText;
    }

    public void setItemCountText(String itemCountText) {
        this.itemCountText = itemCountText;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public void setThumbnailUrl(String thumbnailUrl) {
        this.thumbnailUrl = thumbnailUrl;
    }
}
