package com.nitsutech.poptube.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

    public static final String AUDIO_LANG_ORIGINAL = "original";

    public static final String BUFFER_LOW = "low";
    public static final String BUFFER_MEDIUM = "medium";
    public static final String BUFFER_HIGH = "high";
    public static final String BUFFER_VERY_HIGH = "very_high";

    // Context menu action IDs (core TV actions first, then extended actions)
    public static final String CTX_PLAY = "play";
    public static final String CTX_PLAY_NEXT = "play_next";
    public static final String CTX_PLAY_ROW_MIX = "play_row_mix";
    public static final String CTX_ADD_QUEUE = "add_to_queue";
    public static final String CTX_REMOVE_FROM_QUEUE = "remove_from_queue";
    public static final String CTX_WATCH_LATER = "save_watch_later";
    public static final String CTX_OPEN_CHANNEL = "open_channel";
    public static final String CTX_NOT_INTERESTED = "not_interested";
    public static final String CTX_MARK_WATCHED = "mark_watched";
    public static final String CTX_REMOVE_HISTORY = "remove_from_history";
    public static final String CTX_OPEN_PLAYLIST = "open_playlist";
    public static final String CTX_SEARCH_SIMILAR = "search_similar";
    public static final String CTX_SHARE_LINK = "share_link";

    public static final List<String> DEFAULT_CONTEXT_MENU_ORDER = Collections.unmodifiableList(Arrays.asList(
            CTX_PLAY,
            CTX_PLAY_NEXT,
            CTX_PLAY_ROW_MIX,
            CTX_ADD_QUEUE,
            CTX_REMOVE_FROM_QUEUE,
            CTX_WATCH_LATER,
            CTX_OPEN_CHANNEL,
            CTX_NOT_INTERESTED,
            CTX_MARK_WATCHED,
            CTX_REMOVE_HISTORY,
            CTX_OPEN_PLAYLIST,
            CTX_SEARCH_SIMILAR,
            CTX_SHARE_LINK
    ));

    private List<String> contextMenuOrder = new ArrayList<>(DEFAULT_CONTEXT_MENU_ORDER);
    private Set<String> hiddenContextMenuActions = new LinkedHashSet<>();

    public static final String DECODER_AUTO = "auto";
    public static final String DECODER_HARDWARE = "hardware";
    public static final String DECODER_SOFTWARE = "software";

    public static final String COUNTRY_AUTO = "AUTO";
    public static final String COUNTRY_DEFAULT = "AR";

    public static class ChannelSubtitlePref implements Serializable {
        public boolean enabled;
        public String languageCode;

        public ChannelSubtitlePref() {
        }

        public ChannelSubtitlePref(boolean enabled, String languageCode) {
            this.enabled = enabled;
            this.languageCode = languageCode == null ? "" : languageCode;
        }
    }

    private static final List<String> DEFAULT_RAIL_ORDER = Arrays.asList(
            "search", "home", "shorts", "music", "subscriptions", "playlists", "library", "queue"
    );

    public static final String SCALE_COMPACT = "compact";
    public static final String SCALE_NORMAL = "normal";
    public static final String SCALE_LARGE = "large";

    public static final String TOOLTIP_OFF = "off";
    public static final String TOOLTIP_LONG_PRESS = "long_press";
    public static final String TOOLTIP_ON_FOCUS = "on_focus";

    public static final String VOICE_LANG_ES = "es";
    public static final String VOICE_LANG_EN = "en";

    public static final String ZONE_LEFT = "left";
    public static final String ZONE_RIGHT = "right";
    public static final String ZONE_HIDDEN = "hidden";

    public static final String AUTOPLAY_SRC_MUSIC = "music";
    public static final String AUTOPLAY_SRC_MIX = "mix";
    public static final String AUTOPLAY_SRC_PLAYLIST = "playlist";
    public static final String AUTOPLAY_SRC_WATCH_LATER = "watch_later";
    public static final String AUTOPLAY_SRC_ROW = "row";
    public static final String AUTOPLAY_SRC_ROW_MIX = "row_mix";
    public static final String AUTOPLAY_SRC_QUEUE = "queue";
    public static final String AUTOPLAY_SRC_SINGLE = "single";

    public static final String COMMENT_TRANSLATE_GOOGLE = "google";
    public static final String COMMENT_TRANSLATE_GEMINI = "gemini";
    public static final String COMMENT_TRANSLATE_OPENROUTER = "openrouter";

    public static final String[] ALL_AUTOPLAY_SOURCES = {
            AUTOPLAY_SRC_MUSIC,
            AUTOPLAY_SRC_MIX,
            AUTOPLAY_SRC_PLAYLIST,
            AUTOPLAY_SRC_WATCH_LATER,
            AUTOPLAY_SRC_ROW,
            AUTOPLAY_SRC_ROW_MIX,
            AUTOPLAY_SRC_QUEUE,
            AUTOPLAY_SRC_SINGLE
    };

    public static final String[] ALL_OSD_BUTTON_IDS = {
            "media_mode",
            "queue",
            "subscribe",
            "description",
            "chapters",
            "audio_lang",
            "save",
            "pip",
            "like",
            "dislike",
            "comments",
            "captions",
            "quality",
            "autoplay",
            "more",
            "speed",
            "sleep",
            "screen_off",
            "stats"
    };

    private static final List<String> DEFAULT_LEFT_BUTTONS = Arrays.asList(
            "media_mode", "queue", "subscribe", "description", "chapters", "audio_lang", "save", "pip"
    );
    private static final List<String> DEFAULT_RIGHT_BUTTONS = Arrays.asList(
            "like", "dislike", "comments", "captions", "quality", "autoplay", "more"
    );
    private static final List<String> DEFAULT_HIDDEN_BUTTONS = Arrays.asList(
            "speed", "sleep", "screen_off", "stats"
    );

    private boolean silentOkPause = true;
    private boolean showOkStatusPill = false;
    private boolean musicModePromptEnabled = true;
    private String osdButtonTooltipMode = TOOLTIP_OFF;
    private boolean osdShelvesGridMode = true;
    private String voiceSearchLanguage = VOICE_LANG_ES;
    private String contentCountryCode = COUNTRY_DEFAULT;
    private int osdAutoHideMs = 4000;
    private int seekStepSeconds = 10;
    private boolean seekPreviewConfirmEnabled = false;
    private int preferredMaxHeight = 2160;
    private String preferredCodec = CODEC_AUTO;
    private float defaultSpeed = 1.0f;
    private boolean hideShorts = false;
    private boolean autoPlayNext = true;
    private boolean homeRowAutoLoadQueue = true;
    private boolean ghostMode = false;
    private boolean confirmExitOnBack = false;
    private String commentTranslateProvider = COMMENT_TRANSLATE_GOOGLE;
    private String commentTranslateTargetLang = "es";
    private String geminiApiKey = "";
    private String openRouterApiKey = "";
    private Map<String, Boolean> autoplayBySource = new LinkedHashMap<>();
    private boolean backEntersPip = false;
    private int pipCorner = PIP_BOTTOM_RIGHT;
    private boolean preferMusicSongMode = false;

    // Milestone 4 advanced TV options (SponsorBlock strictly OFF by default)
    private Map<String, SponsorAction> sponsorCategoryActions = new LinkedHashMap<>();
    private boolean returnDislikeEnabled = true;
    private boolean afrEnabled = false;
    private int afrPauseMs = 0;
    public static final String SUB_EDGE_NONE = "none";
    public static final String SUB_EDGE_OUTLINE = "outline";
    public static final String SUB_EDGE_SHADOW = "shadow";
    public static final String SUB_EDGE_RAISED = "raised";
    public static final String SUB_EDGE_DEPRESSED = "depressed";

    public static final String SUB_FONT_SANS_BOLD = "sans_bold";
    public static final String SUB_FONT_SANS = "sans";
    public static final String SUB_FONT_SERIF = "serif";
    public static final String SUB_FONT_SERIF_BOLD = "serif_bold";
    public static final String SUB_FONT_MONO = "monospace";
    public static final String SUB_FONT_CASUAL = "casual";

    public static final String SUB_LANG_OFF = "off";
    public static final String SUB_LANG_ORIGINAL = "original";

    private float subtitleFontSizeSp = 22f;
    private float subtitleBottomPaddingFraction = 0.08f;
    private int subtitleTextColor = 0xFFFFFFFF;
    private int subtitleTextAlpha = 255;
    private int subtitleBgColor = 0xFF000000;
    private int subtitleBgAlpha = 160;
    private String subtitleEdgeStyle = SUB_EDGE_SHADOW;
    private int subtitleEdgeColor = 0xFF000000;
    private String subtitleFontFamily = SUB_FONT_SANS_BOLD;
    private String subtitleAutoTranslateLang = "";
    private String primarySubtitleLanguage = SUB_LANG_ORIGINAL;
    private boolean secondarySubtitlesEnabled = false;
    private String secondarySubtitleLanguage = "es";
    private boolean hideMixesOnHome = false;
    private boolean hideBreakingNews = false;
    private boolean showCategoryChips = false;
    private int seekBackKeyAction = 0; // 0 = seek step, 1 = prev/restart
    private boolean loungeCastEnabled = false;
    private String preferredAudioLanguage = AUDIO_LANG_ORIGINAL;
    private String videoBufferPreset = BUFFER_MEDIUM;
    private String decoderMode = DECODER_AUTO;
    private boolean rememberQualityFromPlayer = true;
    private boolean saveSearchHistoryLocally = false;
    private Map<String, ChannelSubtitlePref> channelSubtitles = new LinkedHashMap<>();
    private List<String> railSectionOrder = new ArrayList<>(DEFAULT_RAIL_ORDER);

    // Configurable OSD buttons & global UI scale preferences
    private List<String> osdLeftButtons = new ArrayList<>(DEFAULT_LEFT_BUTTONS);
    private List<String> osdRightButtons = new ArrayList<>(DEFAULT_RIGHT_BUTTONS);
    private List<String> osdHiddenButtons = new ArrayList<>(DEFAULT_HIDDEN_BUTTONS);
    private int osdLayoutVersion = 0;
    private String osdButtonScale = SCALE_NORMAL;
    private String shelfCardScale = SCALE_NORMAL;
    private String uiTextScale = SCALE_NORMAL;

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

    public boolean isSeekPreviewConfirmEnabled() {
        return seekPreviewConfirmEnabled;
    }

    public void setSeekPreviewConfirmEnabled(boolean seekPreviewConfirmEnabled) {
        this.seekPreviewConfirmEnabled = seekPreviewConfirmEnabled;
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

    public boolean isHomeRowAutoLoadQueue() {
        return homeRowAutoLoadQueue;
    }

    public void setHomeRowAutoLoadQueue(boolean homeRowAutoLoadQueue) {
        this.homeRowAutoLoadQueue = homeRowAutoLoadQueue;
    }

    public boolean isGhostMode() {
        return ghostMode;
    }

    public void setGhostMode(boolean ghostMode) {
        this.ghostMode = ghostMode;
    }

    public boolean isConfirmExitOnBack() {
        return confirmExitOnBack;
    }

    public void setConfirmExitOnBack(boolean confirmExitOnBack) {
        this.confirmExitOnBack = confirmExitOnBack;
    }

    public String getCommentTranslateProvider() {
        if (COMMENT_TRANSLATE_GEMINI.equals(commentTranslateProvider)
                || COMMENT_TRANSLATE_OPENROUTER.equals(commentTranslateProvider)) {
            return commentTranslateProvider;
        }
        return COMMENT_TRANSLATE_GOOGLE;
    }

    public void setCommentTranslateProvider(String commentTranslateProvider) {
        this.commentTranslateProvider = commentTranslateProvider == null
                ? COMMENT_TRANSLATE_GOOGLE : commentTranslateProvider;
    }

    public String getCommentTranslateTargetLang() {
        return "en".equalsIgnoreCase(commentTranslateTargetLang) ? "en" : "es";
    }

    public void setCommentTranslateTargetLang(String commentTranslateTargetLang) {
        this.commentTranslateTargetLang = "en".equalsIgnoreCase(commentTranslateTargetLang) ? "en" : "es";
    }

    public String getGeminiApiKey() {
        return geminiApiKey == null ? "" : geminiApiKey.trim();
    }

    public void setGeminiApiKey(String geminiApiKey) {
        this.geminiApiKey = geminiApiKey == null ? "" : geminiApiKey.trim();
    }

    public String getOpenRouterApiKey() {
        return openRouterApiKey == null ? "" : openRouterApiKey.trim();
    }

    public void setOpenRouterApiKey(String openRouterApiKey) {
        this.openRouterApiKey = openRouterApiKey == null ? "" : openRouterApiKey.trim();
    }

    public static boolean getDefaultAutoplayForSource(String source) {
        if (source == null) {
            return true;
        }
        switch (source) {
            case AUTOPLAY_SRC_ROW:
            case AUTOPLAY_SRC_WATCH_LATER:
            case AUTOPLAY_SRC_SINGLE:
                return false;
            case AUTOPLAY_SRC_MUSIC:
            case AUTOPLAY_SRC_MIX:
            case AUTOPLAY_SRC_PLAYLIST:
            case AUTOPLAY_SRC_ROW_MIX:
            case AUTOPLAY_SRC_QUEUE:
            default:
                return true;
        }
    }

    public boolean isAutoplayEnabledForSource(String source) {
        if (source == null || source.isEmpty()) {
            return autoPlayNext;
        }
        if (autoplayBySource != null && autoplayBySource.containsKey(source)) {
            Boolean val = autoplayBySource.get(source);
            if (val != null) {
                return val;
            }
        }
        return getDefaultAutoplayForSource(source);
    }

    public void setAutoplayEnabledForSource(String source, boolean enabled) {
        if (source == null || source.isEmpty()) {
            this.autoPlayNext = enabled;
            return;
        }
        if (autoplayBySource == null) {
            autoplayBySource = new LinkedHashMap<>();
        }
        autoplayBySource.put(source, enabled);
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
        this.subtitleFontSizeSp = Math.max(12f, Math.min(44f, subtitleFontSizeSp));
    }

    public float getSubtitleBottomPaddingFraction() {
        return subtitleBottomPaddingFraction <= 0f ? 0.08f : subtitleBottomPaddingFraction;
    }

    public void setSubtitleBottomPaddingFraction(float fraction) {
        this.subtitleBottomPaddingFraction = Math.max(0.02f, Math.min(0.40f, fraction));
    }

    public int getSubtitleTextColor() {
        return subtitleTextColor == 0 ? 0xFFFFFFFF : subtitleTextColor;
    }

    public void setSubtitleTextColor(int subtitleTextColor) {
        this.subtitleTextColor = subtitleTextColor == 0 ? 0xFFFFFFFF : subtitleTextColor;
    }

    public int getSubtitleTextAlpha() {
        return subtitleTextAlpha <= 0 ? 255 : Math.min(255, subtitleTextAlpha);
    }

    public void setSubtitleTextAlpha(int subtitleTextAlpha) {
        this.subtitleTextAlpha = Math.max(64, Math.min(255, subtitleTextAlpha));
    }

    public int getSubtitleBgColor() {
        return subtitleBgColor == 0 ? 0xFF000000 : subtitleBgColor;
    }

    public void setSubtitleBgColor(int subtitleBgColor) {
        this.subtitleBgColor = subtitleBgColor == 0 ? 0xFF000000 : subtitleBgColor;
    }

    public int getSubtitleBgAlpha() {
        return subtitleBgAlpha;
    }

    public void setSubtitleBgAlpha(int subtitleBgAlpha) {
        this.subtitleBgAlpha = Math.max(0, Math.min(255, subtitleBgAlpha));
    }

    public String getSubtitleEdgeStyle() {
        return subtitleEdgeStyle == null || subtitleEdgeStyle.isEmpty() ? SUB_EDGE_SHADOW : subtitleEdgeStyle;
    }

    public void setSubtitleEdgeStyle(String subtitleEdgeStyle) {
        this.subtitleEdgeStyle = subtitleEdgeStyle == null ? SUB_EDGE_SHADOW : subtitleEdgeStyle;
    }

    public int getSubtitleEdgeColor() {
        return subtitleEdgeColor == 0 ? 0xFF000000 : subtitleEdgeColor;
    }

    public void setSubtitleEdgeColor(int subtitleEdgeColor) {
        this.subtitleEdgeColor = subtitleEdgeColor == 0 ? 0xFF000000 : subtitleEdgeColor;
    }

    public String getSubtitleFontFamily() {
        return subtitleFontFamily == null || subtitleFontFamily.isEmpty() ? SUB_FONT_SANS_BOLD : subtitleFontFamily;
    }

    public void setSubtitleFontFamily(String subtitleFontFamily) {
        this.subtitleFontFamily = subtitleFontFamily == null ? SUB_FONT_SANS_BOLD : subtitleFontFamily;
    }

    public String getSubtitleAutoTranslateLang() {
        return subtitleAutoTranslateLang == null ? "" : subtitleAutoTranslateLang;
    }

    public void setSubtitleAutoTranslateLang(String lang) {
        this.subtitleAutoTranslateLang = lang == null ? "" : lang;
    }

    public String getPrimarySubtitleLanguage() {
        if (primarySubtitleLanguage == null || primarySubtitleLanguage.isEmpty()) {
            return SUB_LANG_ORIGINAL;
        }
        return primarySubtitleLanguage;
    }

    public void setPrimarySubtitleLanguage(String lang) {
        this.primarySubtitleLanguage = (lang == null || lang.isEmpty()) ? SUB_LANG_ORIGINAL : lang;
    }

    public boolean isSecondarySubtitlesEnabled() {
        return secondarySubtitlesEnabled;
    }

    public void setSecondarySubtitlesEnabled(boolean secondarySubtitlesEnabled) {
        this.secondarySubtitlesEnabled = secondarySubtitlesEnabled;
    }

    public String getSecondarySubtitleLanguage() {
        if (secondarySubtitleLanguage == null || secondarySubtitleLanguage.isEmpty()) {
            return "es";
        }
        return secondarySubtitleLanguage;
    }

    public void setSecondarySubtitleLanguage(String lang) {
        this.secondarySubtitleLanguage = (lang == null || lang.isEmpty()) ? "es" : lang;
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

    public boolean isShowCategoryChips() {
        return showCategoryChips;
    }

    public void setShowCategoryChips(boolean showCategoryChips) {
        this.showCategoryChips = showCategoryChips;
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

    public String getPreferredAudioLanguage() {
        return preferredAudioLanguage == null || preferredAudioLanguage.isEmpty()
                ? AUDIO_LANG_ORIGINAL : preferredAudioLanguage;
    }

    public void setPreferredAudioLanguage(String preferredAudioLanguage) {
        this.preferredAudioLanguage = preferredAudioLanguage == null || preferredAudioLanguage.isEmpty()
                ? AUDIO_LANG_ORIGINAL : preferredAudioLanguage;
    }

    public String getVideoBufferPreset() {
        return videoBufferPreset == null || videoBufferPreset.isEmpty() ? BUFFER_MEDIUM : videoBufferPreset;
    }

    public void setVideoBufferPreset(String videoBufferPreset) {
        this.videoBufferPreset = videoBufferPreset == null ? BUFFER_MEDIUM : videoBufferPreset;
    }

    public String getDecoderMode() {
        return decoderMode == null || decoderMode.isEmpty() ? DECODER_AUTO : decoderMode;
    }

    public void setDecoderMode(String decoderMode) {
        this.decoderMode = decoderMode == null ? DECODER_AUTO : decoderMode;
    }

    public boolean isRememberQualityFromPlayer() {
        return rememberQualityFromPlayer;
    }

    public void setRememberQualityFromPlayer(boolean rememberQualityFromPlayer) {
        this.rememberQualityFromPlayer = rememberQualityFromPlayer;
    }

    public boolean isSaveSearchHistoryLocally() {
        return saveSearchHistoryLocally;
    }

    public void setSaveSearchHistoryLocally(boolean saveSearchHistoryLocally) {
        this.saveSearchHistoryLocally = saveSearchHistoryLocally;
    }

    public ChannelSubtitlePref getChannelSubtitlePref(String channelKey) {
        if (channelSubtitles == null || channelKey == null || channelKey.isEmpty()) {
            return null;
        }
        return channelSubtitles.get(channelKey);
    }

    public void setChannelSubtitlePref(String channelKey, boolean enabled, String languageCode) {
        if (channelKey == null || channelKey.isEmpty()) {
            return;
        }
        if (channelSubtitles == null) {
            channelSubtitles = new LinkedHashMap<>();
        }
        channelSubtitles.put(channelKey, new ChannelSubtitlePref(enabled, languageCode));
    }

    public List<String> getRailSectionOrder() {
        if (railSectionOrder == null) {
            railSectionOrder = new ArrayList<>(DEFAULT_RAIL_ORDER);
        }
        for (String key : DEFAULT_RAIL_ORDER) {
            if (!railSectionOrder.contains(key)) {
                railSectionOrder.add(key);
            }
        }
        return railSectionOrder;
    }

    public boolean moveRailSection(String key, int delta) {
        List<String> order = getRailSectionOrder();
        int idx = order.indexOf(key);
        int nextIdx = idx + delta;
        if (idx < 0 || nextIdx < 0 || nextIdx >= order.size()) {
            return false;
        }
        Collections.swap(order, idx, nextIdx);
        return true;
    }

    public List<String> getOsdLeftButtons() {
        ensureOsdButtonListsInitialized();
        return osdLeftButtons;
    }

    public List<String> getOsdRightButtons() {
        ensureOsdButtonListsInitialized();
        return osdRightButtons;
    }

    public List<String> getOsdHiddenButtons() {
        ensureOsdButtonListsInitialized();
        return osdHiddenButtons;
    }

    public String getOsdButtonZone(String id) {
        ensureOsdButtonListsInitialized();
        if (osdLeftButtons.contains(id)) {
            return ZONE_LEFT;
        }
        if (osdRightButtons.contains(id)) {
            return ZONE_RIGHT;
        }
        return ZONE_HIDDEN;
    }

    public int getOsdButtonIndexInZone(String id) {
        ensureOsdButtonListsInitialized();
        int idx = osdLeftButtons.indexOf(id);
        if (idx >= 0) {
            return idx;
        }
        idx = osdRightButtons.indexOf(id);
        if (idx >= 0) {
            return idx;
        }
        return osdHiddenButtons.indexOf(id);
    }

    public void cycleOsdButtonZone(String id) {
        ensureOsdButtonListsInitialized();
        String cur = getOsdButtonZone(id);
        osdLeftButtons.remove(id);
        osdRightButtons.remove(id);
        osdHiddenButtons.remove(id);
        if (ZONE_LEFT.equals(cur)) {
            osdRightButtons.add(id);
        } else if (ZONE_RIGHT.equals(cur)) {
            osdHiddenButtons.add(id);
        } else {
            osdLeftButtons.add(id);
        }
    }

    public void toggleOsdButtonLeftRight(String id) {
        ensureOsdButtonListsInitialized();
        if (osdLeftButtons.contains(id)) {
            osdLeftButtons.remove(id);
            osdRightButtons.add(id);
        } else if (osdRightButtons.contains(id)) {
            osdRightButtons.remove(id);
            osdLeftButtons.add(id);
        } else {
            osdHiddenButtons.remove(id);
            if (DEFAULT_LEFT_BUTTONS.contains(id)) {
                osdLeftButtons.add(id);
            } else {
                osdRightButtons.add(id);
            }
        }
    }

    public void toggleOsdButtonVisibility(String id) {
        ensureOsdButtonListsInitialized();
        if (osdHiddenButtons.contains(id)) {
            osdHiddenButtons.remove(id);
            if (DEFAULT_LEFT_BUTTONS.contains(id)) {
                osdLeftButtons.add(id);
            } else {
                osdRightButtons.add(id);
            }
        } else {
            osdLeftButtons.remove(id);
            osdRightButtons.remove(id);
            osdHiddenButtons.add(id);
        }
    }

    public boolean moveOsdButton(String id, int delta) {
        ensureOsdButtonListsInitialized();
        List<String> targetList = osdLeftButtons.contains(id) ? osdLeftButtons
                : (osdRightButtons.contains(id) ? osdRightButtons : null);
        if (targetList == null) {
            return false;
        }
        int idx = targetList.indexOf(id);
        int nextIdx = idx + delta;
        if (idx < 0 || nextIdx < 0 || nextIdx >= targetList.size()) {
            return false;
        }
        Collections.swap(targetList, idx, nextIdx);
        return true;
    }

    public void resetOsdLayoutDefaults() {
        osdLeftButtons = new ArrayList<>(DEFAULT_LEFT_BUTTONS);
        osdRightButtons = new ArrayList<>(DEFAULT_RIGHT_BUTTONS);
        osdHiddenButtons = new ArrayList<>(DEFAULT_HIDDEN_BUTTONS);
        osdButtonScale = SCALE_NORMAL;
        osdLayoutVersion = 3;
    }

    public boolean migrateCaptionsBeforeQualityIfNeeded() {
        if (osdLayoutVersion >= 2) {
            return false;
        }
        osdLayoutVersion = 2;
        ensureOsdButtonListsInitialized();
        int qIdx = osdRightButtons.indexOf("quality");
        int cIdx = osdRightButtons.indexOf("captions");
        if (qIdx >= 0 && cIdx == qIdx + 1) {
            Collections.swap(osdRightButtons, qIdx, cIdx);
        }
        return true;
    }

    public boolean migrateOsdLayoutV3IfNeeded() {
        if (osdLayoutVersion >= 3) {
            return false;
        }
        osdLayoutVersion = 3;
        ensureOsdButtonListsInitialized();
        for (String id : DEFAULT_HIDDEN_BUTTONS) {
            osdLeftButtons.remove(id);
            osdRightButtons.remove(id);
            if (!osdHiddenButtons.contains(id)) {
                osdHiddenButtons.add(id);
            }
        }
        if (!osdLeftButtons.contains("subscribe")
                && !osdRightButtons.contains("subscribe")
                && !osdHiddenButtons.contains("subscribe")) {
            int descIdx = osdLeftButtons.indexOf("description");
            if (descIdx >= 0) {
                osdLeftButtons.add(descIdx, "subscribe");
            } else {
                osdLeftButtons.add("subscribe");
            }
        }
        if (!osdLeftButtons.contains("more")
                && !osdRightButtons.contains("more")
                && !osdHiddenButtons.contains("more")) {
            osdRightButtons.add("more");
        }
        return true;
    }

    public boolean migrateOsdLayoutV4IfNeeded() {
        if (osdLayoutVersion >= 4) {
            return false;
        }
        osdLayoutVersion = 4;
        ensureOsdButtonListsInitialized();
        osdLeftButtons.remove("comments");
        osdHiddenButtons.remove("comments");
        if (!osdRightButtons.contains("comments")) {
            int dislikeIdx = osdRightButtons.indexOf("dislike");
            if (dislikeIdx >= 0) {
                osdRightButtons.add(dislikeIdx + 1, "comments");
            } else {
                int captionsIdx = osdRightButtons.indexOf("captions");
                if (captionsIdx >= 0) {
                    osdRightButtons.add(captionsIdx, "comments");
                } else {
                    osdRightButtons.add("comments");
                }
            }
        }
        osdLeftButtons.remove("quality");
        osdHiddenButtons.remove("quality");
        if (!osdRightButtons.contains("quality")) {
            int moreIdx = osdRightButtons.indexOf("more");
            if (moreIdx >= 0) {
                osdRightButtons.add(moreIdx, "quality");
            } else {
                osdRightButtons.add("quality");
            }
        }
        return true;
    }

    public boolean migrateOsdLayoutV5IfNeeded() {
        if (osdLayoutVersion >= 5) {
            return false;
        }
        osdLayoutVersion = 5;
        ensureOsdButtonListsInitialized();
        if (!osdLeftButtons.contains("autoplay")
                && !osdRightButtons.contains("autoplay")
                && !osdHiddenButtons.contains("autoplay")) {
            int moreIdx = osdRightButtons.indexOf("more");
            if (moreIdx >= 0) {
                osdRightButtons.add(moreIdx, "autoplay");
            } else {
                osdRightButtons.add("autoplay");
            }
        }
        return true;
    }

    public boolean migrateOsdLayoutV6IfNeeded() {
        if (osdLayoutVersion >= 6) {
            return false;
        }
        osdLayoutVersion = 6;
        ensureOsdButtonListsInitialized();
        if (osdRightButtons.contains("more")) {
            osdRightButtons.remove("more");
            osdRightButtons.add("more");
        }
        return true;
    }

    private void ensureOsdButtonListsInitialized() {
        if (osdLeftButtons == null) {
            osdLeftButtons = new ArrayList<>(DEFAULT_LEFT_BUTTONS);
        }
        if (osdRightButtons == null) {
            osdRightButtons = new ArrayList<>(DEFAULT_RIGHT_BUTTONS);
        }
        if (osdHiddenButtons == null) {
            osdHiddenButtons = new ArrayList<>(DEFAULT_HIDDEN_BUTTONS);
        }
        for (String id : ALL_OSD_BUTTON_IDS) {
            if (!osdLeftButtons.contains(id)
                    && !osdRightButtons.contains(id)
                    && !osdHiddenButtons.contains(id)) {
                if (DEFAULT_LEFT_BUTTONS.contains(id)) {
                    osdLeftButtons.add(id);
                } else if (DEFAULT_HIDDEN_BUTTONS.contains(id)) {
                    osdHiddenButtons.add(id);
                } else {
                    int moreIdx = osdRightButtons.indexOf("more");
                    if (moreIdx >= 0 && !"more".equals(id)) {
                        osdRightButtons.add(moreIdx, id);
                    } else {
                        osdRightButtons.add(id);
                    }
                }
            }
        }
    }

    public String getOsdButtonScale() {
        return osdButtonScale == null || osdButtonScale.isEmpty() ? SCALE_NORMAL : osdButtonScale;
    }

    public void setOsdButtonScale(String osdButtonScale) {
        this.osdButtonScale = osdButtonScale == null ? SCALE_NORMAL : osdButtonScale;
    }

    public String getShelfCardScale() {
        return shelfCardScale == null || shelfCardScale.isEmpty() ? SCALE_NORMAL : shelfCardScale;
    }

    public void setShelfCardScale(String shelfCardScale) {
        this.shelfCardScale = shelfCardScale == null ? SCALE_NORMAL : shelfCardScale;
    }

    public String getUiTextScale() {
        return uiTextScale == null || uiTextScale.isEmpty() ? SCALE_NORMAL : uiTextScale;
    }

    public void setUiTextScale(String uiTextScale) {
        this.uiTextScale = uiTextScale == null ? SCALE_NORMAL : uiTextScale;
    }

    public boolean isShowOkStatusPill() {
        return showOkStatusPill;
    }

    public void setShowOkStatusPill(boolean showOkStatusPill) {
        this.showOkStatusPill = showOkStatusPill;
    }

    public boolean isMusicModePromptEnabled() {
        return musicModePromptEnabled;
    }

    public void setMusicModePromptEnabled(boolean musicModePromptEnabled) {
        this.musicModePromptEnabled = musicModePromptEnabled;
    }

    public String getOsdButtonTooltipMode() {
        return osdButtonTooltipMode == null || osdButtonTooltipMode.isEmpty()
                ? TOOLTIP_OFF : osdButtonTooltipMode;
    }

    public void setOsdButtonTooltipMode(String osdButtonTooltipMode) {
        this.osdButtonTooltipMode = osdButtonTooltipMode == null ? TOOLTIP_OFF : osdButtonTooltipMode;
    }

    public boolean isOsdShelvesGridMode() {
        return osdShelvesGridMode;
    }

    public void setOsdShelvesGridMode(boolean osdShelvesGridMode) {
        this.osdShelvesGridMode = osdShelvesGridMode;
    }

    public String getVoiceSearchLanguage() {
        return VOICE_LANG_EN.equals(voiceSearchLanguage) ? VOICE_LANG_EN : VOICE_LANG_ES;
    }

    public void setVoiceSearchLanguage(String voiceSearchLanguage) {
        this.voiceSearchLanguage = VOICE_LANG_EN.equals(voiceSearchLanguage)
                ? VOICE_LANG_EN : VOICE_LANG_ES;
    }

    public String getContentCountryCode() {
        if (contentCountryCode == null || contentCountryCode.trim().isEmpty()) {
            return COUNTRY_DEFAULT;
        }
        return contentCountryCode.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public void setContentCountryCode(String contentCountryCode) {
        if (contentCountryCode == null || contentCountryCode.trim().isEmpty()) {
            this.contentCountryCode = COUNTRY_DEFAULT;
            return;
        }
        this.contentCountryCode = contentCountryCode.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public List<String> getContextMenuOrder() {
        List<String> normalized = new ArrayList<>();
        if (contextMenuOrder != null) {
            for (String id : contextMenuOrder) {
                if (id != null && DEFAULT_CONTEXT_MENU_ORDER.contains(id) && !normalized.contains(id)) {
                    normalized.add(id);
                }
            }
        }
        for (String defId : DEFAULT_CONTEXT_MENU_ORDER) {
            if (!normalized.contains(defId)) {
                normalized.add(defId);
            }
        }
        return normalized;
    }

    public void setContextMenuOrder(List<String> order) {
        this.contextMenuOrder = order != null ? new ArrayList<>(order) : new ArrayList<>(DEFAULT_CONTEXT_MENU_ORDER);
    }

    public boolean isContextMenuActionVisible(String actionId) {
        if (actionId == null) return false;
        return hiddenContextMenuActions == null || !hiddenContextMenuActions.contains(actionId);
    }

    public void setContextMenuActionVisible(String actionId, boolean visible) {
        if (actionId == null) return;
        if (hiddenContextMenuActions == null) {
            hiddenContextMenuActions = new LinkedHashSet<>();
        }
        if (visible) {
            hiddenContextMenuActions.remove(actionId);
        } else {
            hiddenContextMenuActions.add(actionId);
        }
    }

    public boolean moveContextMenuAction(String actionId, int delta) {
        List<String> order = getContextMenuOrder();
        int idx = order.indexOf(actionId);
        if (idx < 0) return false;
        int nextIdx = idx + delta;
        if (nextIdx < 0 || nextIdx >= order.size()) return false;
        Collections.swap(order, idx, nextIdx);
        this.contextMenuOrder = order;
        return true;
    }

    public void resetContextMenuDefaults() {
        this.contextMenuOrder = new ArrayList<>(DEFAULT_CONTEXT_MENU_ORDER);
        if (this.hiddenContextMenuActions != null) {
            this.hiddenContextMenuActions.clear();
        }
    }
}
