package com.nitsutech.poptube.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.MixQueueResult;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Unit tests for infinite MixQueueManager, Shuffle, Repeat, Play Next, and Continuation prefetching.
 */
public class MixQueueManagerTest {

    private MediaItem track(String id, String title) {
        return new MediaItem(id, title, "Artist", "");
    }

    @Test
    public void testStartMixAndRepeatModes() {
        MixQueueManager qm = new MixQueueManager();
        MixQueueResult res = new MixQueueResult();
        res.setPlaylistId("RDv1");
        res.setContinuationToken("TOK_2");
        res.setTracks(Arrays.asList(track("v1", "One"), track("v2", "Two"), track("v3", "Three")));

        qm.startMix(track("v1", "One"), res);
        assertEquals("v1", qm.getCurrentTrack().getVideoId());
        assertTrue(qm.shouldPrefetchMore());

        assertEquals("v2", qm.advanceNext(false).getVideoId());
        assertEquals("v3", qm.advanceNext(false).getVideoId());
        assertNull(qm.advanceNext(false)); // Repeat OFF stops at end

        // Cycle to Repeat ALL
        assertEquals(MixQueueManager.RepeatMode.ALL, qm.cycleRepeatMode());
        assertEquals("v1", qm.advanceNext(true).getVideoId());

        // Cycle to Repeat ONE
        assertEquals(MixQueueManager.RepeatMode.ONE, qm.cycleRepeatMode());
        assertEquals("v1", qm.advanceNext(true).getVideoId());
    }

    @Test
    public void testShuffleKeepsCurrentFirstAndNoDuplicates() {
        MixQueueManager qm = new MixQueueManager();
        MixQueueResult res = new MixQueueResult();
        res.setTracks(Arrays.asList(
                track("a", "A"), track("b", "B"), track("c", "C"), track("d", "D"), track("e", "E")));
        qm.startMix(track("c", "C"), res);
        assertEquals(2, qm.getCurrentIndex());

        assertTrue(qm.toggleShuffle());
        assertEquals("c", qm.getCurrentTrack().getVideoId());
        assertEquals(0, qm.getCurrentIndex());

        List<MediaItem> snap = qm.getQueueSnapshot();
        Set<String> unique = new HashSet<>();
        for (MediaItem m : snap) {
            unique.add(m.getVideoId());
        }
        assertEquals(5, unique.size());

        assertFalse(qm.toggleShuffle());
        assertEquals("c", qm.getCurrentTrack().getVideoId());
        assertEquals(2, qm.getCurrentIndex());
    }

    @Test
    public void testPlayNextAndAppendContinuation() {
        MixQueueManager qm = new MixQueueManager();
        MixQueueResult res = new MixQueueResult();
        res.setTracks(Arrays.asList(track("1", "T1"), track("2", "T2")));
        qm.startMix(track("1", "T1"), res);

        qm.playNext(track("99", "Urgent"));
        MediaItem next = qm.advanceNext(false);
        assertNotNull(next);
        assertEquals("99", next.getVideoId());

        qm.appendContinuationTracks(Collections.singletonList(track("3", "T3")), "");
        assertEquals(4, qm.getQueueSnapshot().size());
        assertFalse(qm.shouldPrefetchMore());
    }
}
