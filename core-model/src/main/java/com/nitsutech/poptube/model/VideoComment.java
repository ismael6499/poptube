package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Represents a top-level comment displayed in the player comments drawer.
 */
public class VideoComment implements Serializable {

    private String authorName;
    private String publishedText;
    private String text;
    private String likeCountText;

    public VideoComment() {
    }

    public VideoComment(String authorName, String publishedText, String text, String likeCountText) {
        this.authorName = authorName;
        this.publishedText = publishedText;
        this.text = text;
        this.likeCountText = likeCountText;
    }

    public String getAuthorName() {
        return authorName;
    }

    public void setAuthorName(String authorName) {
        this.authorName = authorName;
    }

    public String getPublishedText() {
        return publishedText;
    }

    public void setPublishedText(String publishedText) {
        this.publishedText = publishedText;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getLikeCountText() {
        return likeCountText;
    }

    public void setLikeCountText(String likeCountText) {
        this.likeCountText = likeCountText;
    }
}
