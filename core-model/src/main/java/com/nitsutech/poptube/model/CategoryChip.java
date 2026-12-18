package com.nitsutech.poptube.model;

import java.io.Serializable;

/**
 * Represents a top filter chip in Home or Music (e.g. All, Music, Gaming, Live).
 */
public class CategoryChip implements Serializable {

    private String title;
    private String params;
    private boolean selected;

    public CategoryChip() {
    }

    public CategoryChip(String title, String params, boolean selected) {
        this.title = title;
        this.params = params;
        this.selected = selected;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getParams() {
        return params;
    }

    public void setParams(String params) {
        this.params = params;
    }

    public boolean isSelected() {
        return selected;
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
    }
}
