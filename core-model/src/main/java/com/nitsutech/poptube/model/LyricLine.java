package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Represents a timed or plain lyric line displayed during Music playback.
 */
public class LyricLine implements Serializable {

    private long startMs;
    private long endMs;
    private String text;

    public LyricLine() {
    }

    public LyricLine(long startMs, long endMs, String text) {
        this.startMs = startMs;
        this.endMs = endMs;
        this.text = text;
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

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
