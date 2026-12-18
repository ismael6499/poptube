package com.nitsutech.poptube.player;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.MixQueueResult;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Manages infinite Music Mix / Radio queues (RD/RDAMVM/RDAO), non-repeating Shuffle,
 * Repeat (OFF/ALL/ONE), Play Next, Add to Queue, Reorder, and Continuation prefetching.
 */
public class MixQueueManager {

    public enum RepeatMode {
        OFF,
        ALL,
        ONE
    }

    private final List<MediaItem> originalOrder = new ArrayList<>();
    private final List<MediaItem> playOrder = new ArrayList<>();
    private int currentIndex = -1;
    private String activePlaylistId = "";
    private String activeMixTitle = "";
    private String continuationToken = "";
    private boolean shuffleEnabled = false;
    private RepeatMode repeatMode = RepeatMode.OFF;
    private boolean fetchingContinuation = false;

    public void startMix(@NonNull MediaItem seed, @Nullable MixQueueResult mixResult) {
        originalOrder.clear();
        playOrder.clear();
        Set<String> seen = new LinkedHashSet<>();

        if (mixResult != null && mixResult.getTracks() != null && !mixResult.getTracks().isEmpty()) {
            for (MediaItem t : mixResult.getTracks()) {
                if (t.getVideoId() != null && seen.add(t.getVideoId())) {
                    originalOrder.add(t);
                }
            }
            activePlaylistId = mixResult.getPlaylistId();
            activeMixTitle = mixResult.getTitle();
            continuationToken = mixResult.getContinuationToken();
        }
        if (seed.getVideoId() != null && seen.add(seed.getVideoId())) {
            originalOrder.add(0, seed);
        }

        playOrder.addAll(originalOrder);
        currentIndex = findIndexByVideoId(playOrder, seed.getVideoId());
        if (currentIndex < 0 && !playOrder.isEmpty()) {
            currentIndex = 0;
        }
        if (shuffleEnabled) {
            applyShuffleKeepingCurrentFirst();
        }
    }

    public void setSingleFallbackQueue(@NonNull MediaItem current, @Nullable List<MediaItem> related) {
        MixQueueResult synthetic = new MixQueueResult();
        synthetic.setPlaylistId(current.getPlaylistId() != null ? current.getPlaylistId() : "");
        List<MediaItem> items = new ArrayList<>();
        items.add(current);
        if (related != null) {
            items.addAll(related);
        }
        synthetic.setTracks(items);
        startMix(current, synthetic);
    }

    public void appendContinuationTracks(@Nullable List<MediaItem> moreTracks, @Nullable String newToken) {
        fetchingContinuation = false;
        continuationToken = newToken == null ? "" : newToken;
        if (moreTracks == null || moreTracks.isEmpty()) {
            return;
        }
        Set<String> existing = new LinkedHashSet<>();
        for (MediaItem m : playOrder) {
            if (m.getVideoId() != null) {
                existing.add(m.getVideoId());
            }
        }
        for (MediaItem m : moreTracks) {
            if (m.getVideoId() != null && existing.add(m.getVideoId())) {
                originalOrder.add(m);
                playOrder.add(m);
            }
        }
    }

    public boolean shouldPrefetchMore() {
        return !fetchingContinuation
                && continuationToken != null
                && !continuationToken.isEmpty()
                && !playOrder.isEmpty()
                && (playOrder.size() - 1 - currentIndex) <= 5;
    }

    public void setFetchingContinuation(boolean fetchingContinuation) {
        this.fetchingContinuation = fetchingContinuation;
    }

    @Nullable
    public MediaItem getCurrentTrack() {
        if (currentIndex >= 0 && currentIndex < playOrder.size()) {
            return playOrder.get(currentIndex);
        }
        return null;
    }

    @Nullable
    public MediaItem advanceNext(boolean fromTrackCompletion) {
        if (playOrder.isEmpty()) {
            return null;
        }
        if (fromTrackCompletion && repeatMode == RepeatMode.ONE) {
            return getCurrentTrack();
        }
        if (currentIndex + 1 < playOrder.size()) {
            currentIndex++;
            return playOrder.get(currentIndex);
        }
        if (repeatMode == RepeatMode.ALL) {
            currentIndex = 0;
            return playOrder.get(0);
        }
        return null;
    }

    @Nullable
    public MediaItem goPrevious() {
        if (playOrder.isEmpty()) {
            return null;
        }
        if (currentIndex > 0) {
            currentIndex--;
            return playOrder.get(currentIndex);
        }
        if (repeatMode == RepeatMode.ALL) {
            currentIndex = playOrder.size() - 1;
            return playOrder.get(currentIndex);
        }
        return playOrder.get(0);
    }

    @Nullable
    public MediaItem jumpTo(int index) {
        if (index >= 0 && index < playOrder.size()) {
            currentIndex = index;
            return playOrder.get(index);
        }
        return null;
    }

    public void playNext(@NonNull MediaItem item) {
        int insertAt = currentIndex >= 0 ? Math.min(currentIndex + 1, playOrder.size()) : 0;
        playOrder.add(insertAt, item);
        if (!originalOrder.contains(item)) {
            originalOrder.add(item);
        }
        if (currentIndex < 0) {
            currentIndex = 0;
        }
    }

    public void addToQueue(@NonNull MediaItem item) {
        playOrder.add(item);
        originalOrder.add(item);
        if (currentIndex < 0) {
            currentIndex = 0;
        }
    }

    public void clear() {
        originalOrder.clear();
        playOrder.clear();
        currentIndex = -1;
        activePlaylistId = "";
        activeMixTitle = "";
        continuationToken = "";
        fetchingContinuation = false;
    }

    public void removeAt(int index) {
        if (index < 0 || index >= playOrder.size()) {
            return;
        }
        playOrder.remove(index);
        if (playOrder.isEmpty()) {
            currentIndex = -1;
        } else if (index < currentIndex) {
            currentIndex--;
        } else if (currentIndex >= playOrder.size()) {
            currentIndex = playOrder.size() - 1;
        }
    }

    public void moveItem(int fromIndex, int toIndex) {
        if (fromIndex < 0 || fromIndex >= playOrder.size()
                || toIndex < 0 || toIndex >= playOrder.size()
                || fromIndex == toIndex) {
            return;
        }
        MediaItem current = getCurrentTrack();
        MediaItem moved = playOrder.remove(fromIndex);
        playOrder.add(toIndex, moved);
        if (current != null) {
            currentIndex = playOrder.indexOf(current);
        }
    }

    public boolean toggleShuffle() {
        shuffleEnabled = !shuffleEnabled;
        MediaItem current = getCurrentTrack();
        if (shuffleEnabled) {
            applyShuffleKeepingCurrentFirst();
        } else {
            playOrder.clear();
            playOrder.addAll(originalOrder);
            currentIndex = current != null ? findIndexByVideoId(playOrder, current.getVideoId()) : 0;
        }
        return shuffleEnabled;
    }

    private void applyShuffleKeepingCurrentFirst() {
        if (playOrder.size() <= 1) {
            return;
        }
        MediaItem current = getCurrentTrack();
        List<MediaItem> rest = new ArrayList<>();
        for (int i = 0; i < playOrder.size(); i++) {
            if (i != currentIndex) {
                rest.add(playOrder.get(i));
            }
        }
        Collections.shuffle(rest, new Random());
        playOrder.clear();
        if (current != null) {
            playOrder.add(current);
        }
        playOrder.addAll(rest);
        currentIndex = 0;
    }

    public RepeatMode cycleRepeatMode() {
        switch (repeatMode) {
            case OFF:
                repeatMode = RepeatMode.ALL;
                break;
            case ALL:
                repeatMode = RepeatMode.ONE;
                break;
            case ONE:
            default:
                repeatMode = RepeatMode.OFF;
                break;
        }
        return repeatMode;
    }

    public void replaceCurrentTrackId(@NonNull MediaItem replacement) {
        if (currentIndex >= 0 && currentIndex < playOrder.size()) {
            playOrder.set(currentIndex, replacement);
        }
    }

    public boolean isShuffleEnabled() {
        return shuffleEnabled;
    }

    public RepeatMode getRepeatMode() {
        return repeatMode;
    }

    public String getActivePlaylistId() {
        return activePlaylistId;
    }

    public String getActiveMixTitle() {
        return activeMixTitle;
    }

    public String getContinuationToken() {
        return continuationToken;
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    @NonNull
    public List<MediaItem> getQueueSnapshot() {
        return new ArrayList<>(playOrder);
    }

    private static int findIndexByVideoId(List<MediaItem> list, String videoId) {
        if (videoId == null) {
            return -1;
        }
        for (int i = 0; i < list.size(); i++) {
            if (videoId.equals(list.get(i).getVideoId())) {
                return i;
            }
        }
        return -1;
    }
}
