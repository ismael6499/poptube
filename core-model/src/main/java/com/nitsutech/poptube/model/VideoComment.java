package com.nitsutech.poptube.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a comment or reply displayed in the player comments drawer.
 */
public class VideoComment implements Serializable {

    private String commentId = "";
    private String authorName = "";
    private String authorAvatarUrl = "";
    private String publishedText = "";
    private String text = "";
    private String likeCountText = "";
    private String replyCountText = "";
    private String repliesToken = "";
    private String likeActionParams = "";
    private String dislikeActionParams = "";
    private List<String> gifUrls = new ArrayList<>();
    private String translatedText = "";
    private boolean showingTranslated = false;
    private int likeState = 0; // 0 = none, 1 = liked, -1 = disliked

    public VideoComment() {
    }

    public VideoComment(String authorName, String publishedText, String text, String likeCountText) {
        this.authorName = authorName;
        this.publishedText = publishedText;
        this.text = text;
        this.likeCountText = likeCountText;
    }

    public String getCommentId() {
        return commentId == null ? "" : commentId;
    }

    public void setCommentId(String commentId) {
        this.commentId = commentId == null ? "" : commentId;
    }

    public String getAuthorAvatarUrl() {
        return authorAvatarUrl == null ? "" : authorAvatarUrl;
    }

    public void setAuthorAvatarUrl(String authorAvatarUrl) {
        this.authorAvatarUrl = authorAvatarUrl == null ? "" : authorAvatarUrl;
    }

    public String getReplyCountText() {
        return replyCountText == null ? "" : replyCountText;
    }

    public void setReplyCountText(String replyCountText) {
        this.replyCountText = replyCountText == null ? "" : replyCountText;
    }

    public String getRepliesToken() {
        return repliesToken == null ? "" : repliesToken;
    }

    public void setRepliesToken(String repliesToken) {
        this.repliesToken = repliesToken == null ? "" : repliesToken;
    }

    public String getLikeActionParams() {
        return likeActionParams == null ? "" : likeActionParams;
    }

    public void setLikeActionParams(String likeActionParams) {
        this.likeActionParams = likeActionParams == null ? "" : likeActionParams;
    }

    public String getDislikeActionParams() {
        return dislikeActionParams == null ? "" : dislikeActionParams;
    }

    public void setDislikeActionParams(String dislikeActionParams) {
        this.dislikeActionParams = dislikeActionParams == null ? "" : dislikeActionParams;
    }

    public List<String> getGifUrls() {
        return gifUrls;
    }

    public void setGifUrls(List<String> gifUrls) {
        this.gifUrls = gifUrls == null ? new ArrayList<>() : gifUrls;
    }

    public String getTranslatedText() {
        return translatedText == null ? "" : translatedText;
    }

    public void setTranslatedText(String translatedText) {
        this.translatedText = translatedText == null ? "" : translatedText;
    }

    public boolean isShowingTranslated() {
        return showingTranslated;
    }

    public void setShowingTranslated(boolean showingTranslated) {
        this.showingTranslated = showingTranslated;
    }

    public int getLikeState() {
        return likeState;
    }

    public void setLikeState(int likeState) {
        this.likeState = likeState;
    }

    public String getDisplayText() {
        if (showingTranslated && translatedText != null && !translatedText.isEmpty()) {
            return translatedText;
        }
        return text == null ? "" : text;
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
