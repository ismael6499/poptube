package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * User-configurable playback, UI, and TV remote ergonomics preferences.
 */
public class PlayerSettings implements Serializable {

    public static final String CODEC_AUTO = "auto";
    public static final String CODEC_AV1 = "av1";
    public static final String CODEC_VP9 = "vp9";
    public static final String CODEC_H264 = "h264";

    public static final int PIP_BOTTOM_RIGHT = 0;
    public static final int PIP_BOTTOM_LEFT = 1;
    public static final int PIP_TOP_LEFT = 2;
    public static final int PIP_TOP_RIGHT = 3;

    private boolean silentOkPause = true;
    private int osdAutoHideMs = 4000;
    private int seekStepSeconds = 10;
    private int preferredMaxHeight = 2160;
    private String preferredCodec = CODEC_AUTO;
    private float defaultSpeed = 1.0f;
    private boolean hideShorts = false;
    private boolean autoPlayNext = true;
    private boolean backEntersPip = false;
    private int pipCorner = PIP_BOTTOM_RIGHT;
    private boolean preferMusicSongMode = true;

    public boolean isSilentOkPause() {
        return silentOkPause;
    }

    public void setSilentOkPause(boolean silentOkPause) {
        this.silentOkPause = silentOkPause;
    }

    public int getOsdAutoHideMs() {
        return osdAutoHideMs;
    }

    public void setOsdAutoHideMs(int osdAutoHideMs) {
        this.osdAutoHideMs = Math.max(1500, osdAutoHideMs);
    }

    public int getSeekStepSeconds() {
        return seekStepSeconds;
    }

    public void setSeekStepSeconds(int seekStepSeconds) {
        this.seekStepSeconds = Math.max(3, seekStepSeconds);
    }

    public int getPreferredMaxHeight() {
        return preferredMaxHeight;
    }

    public void setPreferredMaxHeight(int preferredMaxHeight) {
        this.preferredMaxHeight = preferredMaxHeight;
    }

    public String getPreferredCodec() {
        return preferredCodec;
    }

    public void setPreferredCodec(String preferredCodec) {
        this.preferredCodec = preferredCodec == null ? CODEC_AUTO : preferredCodec;
    }

    public float getDefaultSpeed() {
        return defaultSpeed;
    }

    public void setDefaultSpeed(float defaultSpeed) {
        this.defaultSpeed = defaultSpeed <= 0f ? 1.0f : defaultSpeed;
    }

    public boolean isHideShorts() {
        return hideShorts;
    }

    public void setHideShorts(boolean hideShorts) {
        this.hideShorts = hideShorts;
    }

    public boolean isAutoPlayNext() {
        return autoPlayNext;
    }

    public void setAutoPlayNext(boolean autoPlayNext) {
        this.autoPlayNext = autoPlayNext;
    }

    public boolean isBackEntersPip() {
        return backEntersPip;
    }

    public void setBackEntersPip(boolean backEntersPip) {
        this.backEntersPip = backEntersPip;
    }

    public int getPipCorner() {
        return pipCorner;
    }

    public void setPipCorner(int pipCorner) {
        this.pipCorner = ((pipCorner % 4) + 4) % 4;
    }

    public boolean isPreferMusicSongMode() {
        return preferMusicSongMode;
    }

    public void setPreferMusicSongMode(boolean preferMusicSongMode) {
        this.preferMusicSongMode = preferMusicSongMode;
    }
}
