package com.nitsutech.poptube.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Aggregated result for a browse feed containing category chips and horizontal shelves.
 */
public class HomeFeedResult implements Serializable {

    private List<CategoryChip> chips = new ArrayList<>();
    private List<ShelfSection> shelves = new ArrayList<>();
    private String continuationToken;

    public List<CategoryChip> getChips() {
        return chips;
    }

    public void setChips(List<CategoryChip> chips) {
        this.chips = chips == null ? new ArrayList<>() : new ArrayList<>(chips);
    }

    public List<ShelfSection> getShelves() {
        return shelves;
    }

    public void setShelves(List<ShelfSection> shelves) {
        this.shelves = shelves == null ? new ArrayList<>() : new ArrayList<>(shelves);
    }

    public String getContinuationToken() {
        return continuationToken;
    }

    public void setContinuationToken(String continuationToken) {
        this.continuationToken = continuationToken;
    }
}
