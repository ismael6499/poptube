package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Holds user-configured Google OAuth 2.0 TV & Limited-Input Device Flow credentials.
 */
public class OAuthClientConfig implements Serializable {

    private String clientId = "";
    private String clientSecret = "";

    public OAuthClientConfig() {
    }

    public OAuthClientConfig(String clientId, String clientSecret) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
    }

    public boolean isConfigured() {
        return clientId != null && !clientId.trim().isEmpty();
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId == null ? "" : clientId.trim();
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
    }
}
