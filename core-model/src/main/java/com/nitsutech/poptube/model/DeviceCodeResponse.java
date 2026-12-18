package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Response from Google OAuth 2.0 Device Authorization endpoint.
 */
public class DeviceCodeResponse implements Serializable {

    private String deviceCode;
    private String userCode;
    private String verificationUrl;
    private int expiresInSeconds;
    private int intervalSeconds;

    public String getDeviceCode() {
        return deviceCode;
    }

    public void setDeviceCode(String deviceCode) {
        this.deviceCode = deviceCode;
    }

    public String getUserCode() {
        return userCode;
    }

    public void setUserCode(String userCode) {
        this.userCode = userCode;
    }

    public String getVerificationUrl() {
        return verificationUrl;
    }

    public void setVerificationUrl(String verificationUrl) {
        this.verificationUrl = verificationUrl;
    }

    public int getExpiresInSeconds() {
        return expiresInSeconds;
    }

    public void setExpiresInSeconds(int expiresInSeconds) {
        this.expiresInSeconds = expiresInSeconds;
    }

    public int getIntervalSeconds() {
        return Math.max(5, intervalSeconds);
    }

    public void setIntervalSeconds(int intervalSeconds) {
        this.intervalSeconds = intervalSeconds;
    }
}
