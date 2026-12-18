package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Represents an individual video, video-only, or audio-only stream variant.
 */
public class StreamVariant implements Serializable {

    private String url;
    private String mimeType;
    private String codec;
    private String resolution;
    private int height;
    private int fps;
    private int bitrate;
    private boolean videoOnly;
    private boolean audioOnly;
    private boolean muxed;
    private String language;
    private String languageCode;
    private String audioTrackId;
    private boolean audioOriginal;
    private boolean audioDefault;
    private int itag;

    public String getDisplayLabel() {
        if (audioOnly) {
            int kbps = bitrate > 0 ? bitrate / 1000 : 0;
            String trackName = (language != null && !language.isEmpty()) ? language : "Original";
            String tech = kbps > 0 ? kbps + " kbps (" + (codec != null ? codec : "audio") + ")" : "Audio";
            return trackName + " \u00B7 " + tech;
        }
        String base = resolution != null && !resolution.isEmpty() ? resolution : (height > 0 ? height + "p" : "Auto");
        if (fps > 30 && !base.contains(String.valueOf(fps))) {
            base += fps;
        }
        if (codec != null && !codec.isEmpty()) {
            base += " \u00B7 " + codec.toUpperCase();
        }
        return base;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public String getCodec() {
        return codec;
    }

    public void setCodec(String codec) {
        this.codec = codec;
    }

    public String getResolution() {
        return resolution;
    }

    public void setResolution(String resolution) {
        this.resolution = resolution;
    }

    public int getHeight() {
        return height;
    }

    public void setHeight(int height) {
        this.height = height;
    }

    public int getFps() {
        return fps;
    }

    public void setFps(int fps) {
        this.fps = fps;
    }

    public int getBitrate() {
        return bitrate;
    }

    public void setBitrate(int bitrate) {
        this.bitrate = bitrate;
    }

    public boolean isVideoOnly() {
        return videoOnly;
    }

    public void setVideoOnly(boolean videoOnly) {
        this.videoOnly = videoOnly;
    }

    public boolean isAudioOnly() {
        return audioOnly;
    }

    public void setAudioOnly(boolean audioOnly) {
        this.audioOnly = audioOnly;
    }

    public boolean isMuxed() {
        return muxed;
    }

    public void setMuxed(boolean muxed) {
        this.muxed = muxed;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getLanguageCode() {
        return languageCode;
    }

    public void setLanguageCode(String languageCode) {
        this.languageCode = languageCode;
    }

    public String getAudioTrackId() {
        return audioTrackId;
    }

    public void setAudioTrackId(String audioTrackId) {
        this.audioTrackId = audioTrackId;
    }

    public boolean isAudioOriginal() {
        return audioOriginal;
    }

    public void setAudioOriginal(boolean audioOriginal) {
        this.audioOriginal = audioOriginal;
    }

    public boolean isAudioDefault() {
        return audioDefault;
    }

    public void setAudioDefault(boolean audioDefault) {
        this.audioDefault = audioDefault;
    }

    public int getItag() {
        return itag;
    }

    public void setItag(int itag) {
        this.itag = itag;
    }
}
