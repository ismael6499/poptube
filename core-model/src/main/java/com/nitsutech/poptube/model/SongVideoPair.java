package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Links an official YouTube Music audio track (ATV) with its Official Music Video (OMV) counterpart.
 */
public class SongVideoPair implements Serializable {

    private String songVideoId;
    private String musicVideoId;
    private String songTitle;
    private String musicVideoTitle;
    private String artist;
    private String artworkUrl;

    public SongVideoPair() {
    }

    public SongVideoPair(
            String songVideoId,
            String musicVideoId,
            String songTitle,
            String musicVideoTitle,
            String artist,
            String artworkUrl
    ) {
        this.songVideoId = songVideoId;
        this.musicVideoId = musicVideoId;
        this.songTitle = songTitle;
        this.musicVideoTitle = musicVideoTitle;
        this.artist = artist;
        this.artworkUrl = artworkUrl;
    }

    public String getSongVideoId() {
        return songVideoId;
    }

    public void setSongVideoId(String songVideoId) {
        this.songVideoId = songVideoId;
    }

    public String getMusicVideoId() {
        return musicVideoId;
    }

    public void setMusicVideoId(String musicVideoId) {
        this.musicVideoId = musicVideoId;
    }

    public String getSongTitle() {
        return songTitle;
    }

    public void setSongTitle(String songTitle) {
        this.songTitle = songTitle;
    }

    public String getMusicVideoTitle() {
        return musicVideoTitle;
    }

    public void setMusicVideoTitle(String musicVideoTitle) {
        this.musicVideoTitle = musicVideoTitle;
    }

    public String getArtist() {
        return artist;
    }

    public void setArtist(String artist) {
        this.artist = artist;
    }

    public String getArtworkUrl() {
        return artworkUrl;
    }

    public void setArtworkUrl(String artworkUrl) {
        this.artworkUrl = artworkUrl;
    }
}
