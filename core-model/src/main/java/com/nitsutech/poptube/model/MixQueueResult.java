package com.nitsutech.poptube.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Holds a resolved YouTube Radio/Mix queue page along with infinite continuation token.
 */
public class MixQueueResult implements Serializable {

    private String playlistId = "";
    private String title = "";
    private String continuationToken = "";
    private int currentIndex = 0;
    private List<MediaItem> tracks = new ArrayList<>();

    public String getPlaylistId() {
        return playlistId;
    }

    public void setPlaylistId(String playlistId) {
        this.playlistId = playlistId == null ? "" : playlistId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title == null ? "" : title;
    }

    public String getContinuationToken() {
        return continuationToken;
    }

    public void setContinuationToken(String continuationToken) {
        this.continuationToken = continuationToken == null ? "" : continuationToken;
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    public void setCurrentIndex(int currentIndex) {
        this.currentIndex = currentIndex;
    }

    public List<MediaItem> getTracks() {
        return tracks;
    }

    public void setTracks(List<MediaItem> tracks) {
        this.tracks = tracks == null ? new ArrayList<>() : tracks;
    }
}
