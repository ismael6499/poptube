package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Represents a playable video, music track, mix, or shelf card item across PopTube.
 */
public class MediaItem implements Serializable {

    public enum MusicVideoType {
        NONE,
        OMV,
        ATV,
        UGC
    }

    public enum CardKind {
        VIDEO,
        SHORT,
        MUSIC_TRACK,
        CHANNEL,
        PLAYLIST,
        TOPIC_SEARCH,
        REFRESH_HOME
    }

    private String videoId;
    private String playlistId;
    private String title;
    private String channelName;
    private String channelId;
    private String channelAvatarUrl;
    private String thumbnailUrl;
    private long durationSeconds;
    private String durationText;
    private String viewCountText;
    private String publishedTimeText;
    private boolean live;
    private boolean shortForm;
    private boolean musicItem;
    private MusicVideoType musicVideoType = MusicVideoType.NONE;
    private String pairedVideoId;
    private CardKind cardKind = CardKind.VIDEO;
    private String searchQuery;
    private String playlistCountText;

    public MediaItem() {
    }

    public MediaItem(String videoId, String title, String channelName, String thumbnailUrl) {
        this.videoId = videoId;
        this.title = title;
        this.channelName = channelName;
        this.thumbnailUrl = thumbnailUrl;
    }

    public String getWatchUrl() {
        if (videoId == null || videoId.isEmpty()) {
            return "";
        }
        return "https://www.youtube.com/watch?v=" + videoId;
    }

    public String getVideoId() {
        return videoId;
    }

    public void setVideoId(String videoId) {
        this.videoId = videoId;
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

    public String getChannelName() {
        return channelName;
    }

    public void setChannelName(String channelName) {
        this.channelName = channelName;
    }

    public String getChannelId() {
        return channelId;
    }

    public void setChannelId(String channelId) {
        this.channelId = channelId;
    }

    public String getChannelAvatarUrl() {
        return channelAvatarUrl;
    }

    public void setChannelAvatarUrl(String channelAvatarUrl) {
        this.channelAvatarUrl = channelAvatarUrl;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public void setThumbnailUrl(String thumbnailUrl) {
        this.thumbnailUrl = thumbnailUrl;
    }

    public long getDurationSeconds() {
        return durationSeconds;
    }

    public void setDurationSeconds(long durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    public String getDurationText() {
        return durationText;
    }

    public void setDurationText(String durationText) {
        this.durationText = durationText;
    }

    public String getViewCountText() {
        return viewCountText;
    }

    public void setViewCountText(String viewCountText) {
        this.viewCountText = viewCountText;
    }

    public String getPublishedTimeText() {
        return publishedTimeText;
    }

    public void setPublishedTimeText(String publishedTimeText) {
        this.publishedTimeText = publishedTimeText;
    }

    public boolean isLive() {
        return live;
    }

    public void setLive(boolean live) {
        this.live = live;
    }

    public boolean isShortForm() {
        return shortForm;
    }

    public void setShortForm(boolean shortForm) {
        this.shortForm = shortForm;
    }

    public boolean isMusicItem() {
        return musicItem;
    }

    public void setMusicItem(boolean musicItem) {
        this.musicItem = musicItem;
    }

    public MusicVideoType getMusicVideoType() {
        return musicVideoType;
    }

    public void setMusicVideoType(MusicVideoType musicVideoType) {
        this.musicVideoType = musicVideoType == null ? MusicVideoType.NONE : musicVideoType;
    }

    public String getPairedVideoId() {
        return pairedVideoId;
    }

    public void setPairedVideoId(String pairedVideoId) {
        this.pairedVideoId = pairedVideoId;
    }

    public CardKind getCardKind() {
        return cardKind;
    }

    public void setCardKind(CardKind cardKind) {
        this.cardKind = cardKind == null ? CardKind.VIDEO : cardKind;
    }

    public String getSearchQuery() {
        return searchQuery;
    }

    public void setSearchQuery(String searchQuery) {
        this.searchQuery = searchQuery;
    }

    public String getPlaylistCountText() {
        return playlistCountText;
    }

    public void setPlaylistCountText(String playlistCountText) {
        this.playlistCountText = playlistCountText;
    }
}
