package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Represents a signed-in Google/YouTube account profile or Guest session.
 */
public class AccountProfile implements Serializable {

    private String id;
    private String displayName;
    private String handle;
    private String email;
    private String avatarUrl;
    private String accessToken;
    private String refreshToken;
    private long expiresAtMs;
    private boolean guest;

    public AccountProfile() {
    }

    public static AccountProfile createGuest(String guestName) {
        AccountProfile p = new AccountProfile();
        p.id = "guest";
        p.displayName = guestName;
        p.guest = true;
        return p;
    }

    public boolean isTokenExpired() {
        return accessToken == null || accessToken.isEmpty() || System.currentTimeMillis() >= (expiresAtMs - 60_000L);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getHandle() {
        return handle;
    }

    public void setHandle(String handle) {
        this.handle = handle;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }

    public long getExpiresAtMs() {
        return expiresAtMs;
    }

    public void setExpiresAtMs(long expiresAtMs) {
        this.expiresAtMs = expiresAtMs;
    }

    public boolean isGuest() {
        return guest;
    }

    public void setGuest(boolean guest) {
        this.guest = guest;
    }
}
