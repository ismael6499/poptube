package com.nitsutech.poptube.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.nitsutech.poptube.model.PlayerSettings;
import com.nitsutech.poptube.model.SponsorSegment;
import com.nitsutech.poptube.model.VoteStats;

import org.junit.Test;

import java.util.List;

/**
 * Unit tests for Milestone 4 SponsorBlock defaults/parsing and Return YouTube Dislike stats.
 */
public class Milestone4ClientsTest {

    @Test
    public void testSponsorBlockDefaultsAllOff() {
        PlayerSettings settings = new PlayerSettings();
        assertFalse(settings.isAnySponsorCategoryEnabled());
        for (String cat : PlayerSettings.SPONSOR_CATEGORIES) {
            assertEquals(PlayerSettings.SponsorAction.OFF, settings.getSponsorAction(cat));
        }

        settings.setSponsorAction("music_offtopic", PlayerSettings.SponsorAction.AUTO_SKIP);
        assertTrue(settings.isAnySponsorCategoryEnabled());
    }

    @Test
    public void testParseSponsorSegmentsJson() {
        SponsorBlockClient client = new SponsorBlockClient();
        String json = "[{\"category\":\"sponsor\",\"UUID\":\"u1\",\"segment\":[12.5,35.0]},"
                + "{\"category\":\"music_offtopic\",\"UUID\":\"u2\",\"segment\":[180.0,210.5]}]";
        List<SponsorSegment> list = client.parseSegmentsJson(json);
        assertEquals(2, list.size());
        assertEquals("sponsor", list.get(0).getCategory());
        assertEquals(12500L, list.get(0).getStartMs());
        assertTrue(list.get(0).containsPosition(20000L));
        assertFalse(list.get(0).containsPosition(40000L));
        assertEquals("music_offtopic", list.get(1).getCategory());
    }

    @Test
    public void testReturnYouTubeDislikeParserAndFormatter() {
        ReturnYouTubeDislikeClient client = new ReturnYouTubeDislikeClient();
        VoteStats stats = client.parseVoteStatsJson("{\"likes\":15400,\"dislikes\":1250,\"rating\":4.7}");
        assertNotNull(stats);
        assertEquals(15400L, stats.getLikes());
        assertEquals(1250L, stats.getDislikes());
        assertEquals("15.4K", ReturnYouTubeDislikeClient.formatCompactCount(stats.getLikes()));
        assertEquals("1.3K", ReturnYouTubeDislikeClient.formatCompactCount(stats.getDislikes()));
        assertEquals("980", ReturnYouTubeDislikeClient.formatCompactCount(980L));
    }
}
