package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Represents a timestamped chapter marker inside a video.
 */
public class VideoChapter implements Serializable {

    private String title;
    private long startMs;
    private String thumbnailUrl;

    public VideoChapter() {
    }

    public VideoChapter(String title, long startMs, String thumbnailUrl) {
        this.title = title;
        this.startMs = startMs;
        this.thumbnailUrl = thumbnailUrl;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public long getStartMs() {
        return startMs;
    }

    public void setStartMs(long startMs) {
        this.startMs = startMs;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public void setThumbnailUrl(String thumbnailUrl) {
        this.thumbnailUrl = thumbnailUrl;
    }
}
