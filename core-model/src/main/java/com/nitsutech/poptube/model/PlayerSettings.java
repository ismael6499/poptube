package com.nitsutech.poptube.model;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * User-configurable playback, UI, SponsorBlock, AFR, subtitles, and TV remote ergonomics preferences.
 */
public class PlayerSettings implements Serializable {

    public enum SponsorAction {
        OFF,
        SKIP_BUTTON,
        AUTO_SKIP,
        HIGHLIGHT_ONLY
    }

    public static final String[] SPONSOR_CATEGORIES = {
            "sponsor",
            "music_offtopic",
            "intro",
            "outro",
            "selfpromo",
            "interaction",
            "preview",
            "filler"
    };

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

    // Milestone 4 advanced TV options (SponsorBlock strictly OFF by default)
    private Map<String, SponsorAction> sponsorCategoryActions = new LinkedHashMap<>();
    private boolean returnDislikeEnabled = true;
    private boolean afrEnabled = false;
    private int afrPauseMs = 0;
    private float subtitleFontSizeSp = 22f;
    private int subtitleBgAlpha = 160;
    private boolean hideMixesOnHome = false;
    private boolean hideBreakingNews = false;
    private int seekBackKeyAction = 0; // 0 = seek step, 1 = prev/restart
    private boolean loungeCastEnabled = false;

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

    public SponsorAction getSponsorAction(String category) {
        if (sponsorCategoryActions == null) {
            sponsorCategoryActions = new LinkedHashMap<>();
        }
        SponsorAction action = sponsorCategoryActions.get(category);
        return action != null ? action : SponsorAction.OFF;
    }

    public void setSponsorAction(String category, SponsorAction action) {
        if (sponsorCategoryActions == null) {
            sponsorCategoryActions = new LinkedHashMap<>();
        }
        sponsorCategoryActions.put(category, action == null ? SponsorAction.OFF : action);
    }

    public boolean isAnySponsorCategoryEnabled() {
        for (String cat : SPONSOR_CATEGORIES) {
            if (getSponsorAction(cat) != SponsorAction.OFF) {
                return true;
            }
        }
        return false;
    }

    public boolean isReturnDislikeEnabled() {
        return returnDislikeEnabled;
    }

    public void setReturnDislikeEnabled(boolean returnDislikeEnabled) {
        this.returnDislikeEnabled = returnDislikeEnabled;
    }

    public boolean isAfrEnabled() {
        return afrEnabled;
    }

    public void setAfrEnabled(boolean afrEnabled) {
        this.afrEnabled = afrEnabled;
    }

    public int getAfrPauseMs() {
        return afrPauseMs;
    }

    public void setAfrPauseMs(int afrPauseMs) {
        this.afrPauseMs = Math.max(0, afrPauseMs);
    }

    public float getSubtitleFontSizeSp() {
        return subtitleFontSizeSp <= 0f ? 22f : subtitleFontSizeSp;
    }

    public void setSubtitleFontSizeSp(float subtitleFontSizeSp) {
        this.subtitleFontSizeSp = Math.max(14f, Math.min(36f, subtitleFontSizeSp));
    }

    public int getSubtitleBgAlpha() {
        return subtitleBgAlpha;
    }

    public void setSubtitleBgAlpha(int subtitleBgAlpha) {
        this.subtitleBgAlpha = Math.max(0, Math.min(255, subtitleBgAlpha));
    }

    public boolean isHideMixesOnHome() {
        return hideMixesOnHome;
    }

    public void setHideMixesOnHome(boolean hideMixesOnHome) {
        this.hideMixesOnHome = hideMixesOnHome;
    }

    public boolean isHideBreakingNews() {
        return hideBreakingNews;
    }

    public void setHideBreakingNews(boolean hideBreakingNews) {
        this.hideBreakingNews = hideBreakingNews;
    }

    public int getSeekBackKeyAction() {
        return seekBackKeyAction;
    }

    public void setSeekBackKeyAction(int seekBackKeyAction) {
        this.seekBackKeyAction = seekBackKeyAction;
    }

    public boolean isLoungeCastEnabled() {
        return loungeCastEnabled;
    }

    public void setLoungeCastEnabled(boolean loungeCastEnabled) {
        this.loungeCastEnabled = loungeCastEnabled;
    }
}
