package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Represents a SponsorBlock segment interval on the video timeline.
 */
public class SponsorSegment implements Serializable {

    private String uuid;
    private String category;
    private long startMs;
    private long endMs;

    public SponsorSegment() {
    }

    public SponsorSegment(String uuid, String category, long startMs, long endMs) {
        this.uuid = uuid;
        this.category = category;
        this.startMs = startMs;
        this.endMs = endMs;
    }

    public String getUuid() {
        return uuid;
    }

    public void setUuid(String uuid) {
        this.uuid = uuid;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public long getStartMs() {
        return startMs;
    }

    public void setStartMs(long startMs) {
        this.startMs = startMs;
    }

    public long getEndMs() {
        return endMs;
    }

    public void setEndMs(long endMs) {
        this.endMs = endMs;
    }

    public boolean containsPosition(long positionMs) {
        return positionMs >= startMs && positionMs < endMs;
    }
}
