package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Holds Return YouTube Dislike engagement counts for a video.
 */
public class VoteStats implements Serializable {

    private long likes;
    private long dislikes;
    private double rating;

    public VoteStats() {
    }

    public VoteStats(long likes, long dislikes, double rating) {
        this.likes = likes;
        this.dislikes = dislikes;
        this.rating = rating;
    }

    public long getLikes() {
        return likes;
    }

    public void setLikes(long likes) {
        this.likes = likes;
    }

    public long getDislikes() {
        return dislikes;
    }

    public void setDislikes(long dislikes) {
        this.dislikes = dislikes;
    }

    public double getRating() {
        return rating;
    }

    public void setRating(double rating) {
        this.rating = rating;
    }
}
