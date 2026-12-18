package com.nitsutech.poptube.ui;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Manages TV navigation rail history so pressing Back walks backward through visited tabs
 * and only exits the app at the root Home tab.
 */
public class NavigationStack {

    public enum Section {
        SEARCH,
        HOME,
        SHORTS,
        MUSIC,
        SUBSCRIPTIONS,
        PLAYLISTS,
        LIBRARY,
        QUEUE,
        SETTINGS
    }

    private final Deque<Section> history = new ArrayDeque<>();
    private Section current = Section.HOME;

    public Section getCurrent() {
        return current;
    }

    public void navigateTo(Section target) {
        if (target == null || target == current) {
            return;
        }
        if (target == Section.HOME) {
            history.clear();
            current = Section.HOME;
            return;
        }
        if (history.isEmpty() || history.peek() != current) {
            history.push(current);
        }
        current = target;
    }

    public Section popBack() {
        if (!history.isEmpty()) {
            current = history.pop();
            return current;
        }
        if (current != Section.HOME) {
            current = Section.HOME;
            return current;
        }
        return null;
    }

    public boolean isAtRoot() {
        return current == Section.HOME && history.isEmpty();
    }
}
