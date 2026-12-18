package com.nitsutech.poptube.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Full extracted stream and metadata bundle required to play a video and populate the player OSD.
 */
public class PlaybackInfo implements Serializable {

    private String videoId;
    private String title;
    private String channelName;
    private String channelId;
    private String channelAvatarUrl;
    private String thumbnailUrl;
    private long durationSeconds;
    private long viewCount;
    private long likeCount;
    private String description;
    private boolean live;
    private boolean musicContent;
    private String hlsUrl;
    private String dashMpdUrl;
    private List<StreamVariant> muxedStreams = new ArrayList<>();
    private List<StreamVariant> videoOnlyStreams = new ArrayList<>();
    private List<StreamVariant> audioStreams = new ArrayList<>();
    private List<SubtitleTrack> subtitles = new ArrayList<>();
    private List<VideoChapter> chapters = new ArrayList<>();
    private List<MediaItem> relatedItems = new ArrayList<>();

    public String getVideoId() {
        return videoId;
    }

    public void setVideoId(String videoId) {
        this.videoId = videoId;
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

    public long getViewCount() {
        return viewCount;
    }

    public void setViewCount(long viewCount) {
        this.viewCount = viewCount;
    }

    public long getLikeCount() {
        return likeCount;
    }

    public void setLikeCount(long likeCount) {
        this.likeCount = likeCount;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isLive() {
        return live;
    }

    public void setLive(boolean live) {
        this.live = live;
    }

    public boolean isMusicContent() {
        return musicContent;
    }

    public void setMusicContent(boolean musicContent) {
        this.musicContent = musicContent;
    }

    public String getHlsUrl() {
        return hlsUrl;
    }

    public void setHlsUrl(String hlsUrl) {
        this.hlsUrl = hlsUrl;
    }

    public String getDashMpdUrl() {
        return dashMpdUrl;
    }

    public void setDashMpdUrl(String dashMpdUrl) {
        this.dashMpdUrl = dashMpdUrl;
    }

    public List<StreamVariant> getMuxedStreams() {
        return muxedStreams;
    }

    public void setMuxedStreams(List<StreamVariant> muxedStreams) {
        this.muxedStreams = muxedStreams == null ? new ArrayList<>() : new ArrayList<>(muxedStreams);
    }

    public List<StreamVariant> getVideoOnlyStreams() {
        return videoOnlyStreams;
    }

    public void setVideoOnlyStreams(List<StreamVariant> videoOnlyStreams) {
        this.videoOnlyStreams = videoOnlyStreams == null ? new ArrayList<>() : new ArrayList<>(videoOnlyStreams);
    }

    public List<StreamVariant> getAudioStreams() {
        return audioStreams;
    }

    public void setAudioStreams(List<StreamVariant> audioStreams) {
        this.audioStreams = audioStreams == null ? new ArrayList<>() : new ArrayList<>(audioStreams);
    }

    public List<SubtitleTrack> getSubtitles() {
        return subtitles;
    }

    public void setSubtitles(List<SubtitleTrack> subtitles) {
        this.subtitles = subtitles == null ? new ArrayList<>() : new ArrayList<>(subtitles);
    }

    public List<VideoChapter> getChapters() {
        return chapters;
    }

    public void setChapters(List<VideoChapter> chapters) {
        this.chapters = chapters == null ? new ArrayList<>() : new ArrayList<>(chapters);
    }

    public List<MediaItem> getRelatedItems() {
        return relatedItems;
    }

    public void setRelatedItems(List<MediaItem> relatedItems) {
        this.relatedItems = relatedItems == null ? new ArrayList<>() : new ArrayList<>(relatedItems);
    }
}
