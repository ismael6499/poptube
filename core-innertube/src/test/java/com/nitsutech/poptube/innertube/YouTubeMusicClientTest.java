package com.nitsutech.poptube.innertube;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.nitsutech.poptube.model.HomeFeedResult;
import com.nitsutech.poptube.model.LyricLine;
import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.MixQueueResult;

import org.junit.Test;

import java.util.List;

/**
 * Offline unit tests for YouTubeMusicClient JSON parsers (WEB_REMIX mood chips, RD mix queues, lyrics).
 */
public class YouTubeMusicClientTest {

    @Test
    public void testParseMusicBrowseJson() {
        YouTubeMusicClient client = new YouTubeMusicClient();
        String mockBrowse = "{\"contents\":{\"singleColumnBrowseResultsRenderer\":{\"tabs\":[{\"tabRenderer\":{\"content\":{\"sectionListRenderer\":{\"header\":{\"chipCloudRenderer\":{\"chips\":[{\"chipCloudChipRenderer\":{\"text\":{\"runs\":[{\"text\":\"Relax\"}]},\"navigationEndpoint\":{\"browseEndpoint\":{\"params\":\"FEmusic_mood_relax\"}},\"isSelected\":false}}]}},\"contents\":[{\"musicCarouselShelfRenderer\":{\"header\":{\"musicCarouselShelfBasicHeaderRenderer\":{\"title\":{\"runs\":[{\"text\":\"Quick picks\"}]}}},\"contents\":[{\"musicTwoRowItemRenderer\":{\"title\":{\"runs\":[{\"text\":\"Midnight City\"}]},\"subtitle\":{\"runs\":[{\"text\":\"M83\"}]},\"thumbnailRenderer\":{\"musicThumbnailRenderer\":{\"thumbnail\":{\"thumbnails\":[{\"url\":\"https://i.ytimg.com/vi/abc/0.jpg\"}]}}},\"navigationEndpoint\":{\"watchEndpoint\":{\"videoId\":\"dX3k_QDnzHE\",\"playlistId\":\"RDAMVMdX3k_QDnzHE\",\"watchEndpointMusicSupportedConfigs\":{\"watchEndpointMusicConfig\":{\"musicVideoType\":\"MUSIC_VIDEO_TYPE_ATV\"}}}}}}]}}]}}}}]}}}";
        HomeFeedResult res = client.parseMusicBrowseJson(mockBrowse, "");
        assertEquals(2, res.getChips().size()); // "All" + "Relax"
        assertEquals("Relax", res.getChips().get(1).getTitle());
        assertEquals(1, res.getShelves().size());
        assertTrue(res.getShelves().get(0).isSquareCards());
        MediaItem track = res.getShelves().get(0).getItems().get(0);
        assertEquals("dX3k_QDnzHE", track.getVideoId());
        assertEquals("RDAMVMdX3k_QDnzHE", track.getPlaylistId());
        assertEquals(MediaItem.MusicVideoType.ATV, track.getMusicVideoType());
    }

    @Test
    public void testParseMixNextJsonAndContinuation() {
        YouTubeMusicClient client = new YouTubeMusicClient();
        String mockNext = "{\"contents\":{\"singleColumnMusicWatchNextResultsRenderer\":{\"tabbedRenderer\":{\"watchNextTabbedResultsRenderer\":{\"tabs\":[{\"tabRenderer\":{\"content\":{\"musicQueueRenderer\":{\"content\":{\"playlistPanelRenderer\":{\"title\":\"My Mix\",\"playlistId\":\"RD123\",\"currentIndex\":0,\"contents\":[{\"playlistPanelVideoRenderer\":{\"videoId\":\"v1\",\"title\":{\"runs\":[{\"text\":\"Track 1\"}]},\"shortBylineText\":{\"runs\":[{\"text\":\"Artist A\"}]},\"lengthText\":{\"simpleText\":\"3:22\"}}},{\"playlistPanelVideoRenderer\":{\"videoId\":\"v2\",\"title\":{\"runs\":[{\"text\":\"Track 2\"}]},\"shortBylineText\":{\"runs\":[{\"text\":\"Artist B\"}]},\"lengthText\":{\"simpleText\":\"4:05\"}}}],\"continuations\":[{\"nextRadioContinuationData\":{\"continuation\":\"NEXT_MIX_TOKEN\"}}]}}}}}}]}}}}}";
        MixQueueResult mix = client.parseMixNextJson(mockNext, "RD123");
        assertEquals("My Mix", mix.getTitle());
        assertEquals("RD123", mix.getPlaylistId());
        assertEquals("NEXT_MIX_TOKEN", mix.getContinuationToken());
        assertEquals(2, mix.getTracks().size());
        assertEquals("Track 2", mix.getTracks().get(1).getTitle());
    }

    @Test
    public void testParseTimedAndPlainLyrics() {
        YouTubeMusicClient client = new YouTubeMusicClient();
        String timed = "{\"contents\":{\"timedLyricsModel\":{\"lyricsData\":[{\"lyricLine\":\"Line one\",\"cueRange\":{\"startTimeMilliseconds\":\"1000\",\"endTimeMilliseconds\":\"3000\"}}]}}}";
        List<LyricLine> lines = client.parseLyricsJson(timed);
        assertEquals(1, lines.size());
        assertEquals(1000L, lines.get(0).getStartMs());
        assertEquals("Line one", lines.get(0).getText());

        String plain = "{\"contents\":{\"sectionListRenderer\":{\"contents\":[{\"musicDescriptionShelfRenderer\":{\"description\":{\"runs\":[{\"text\":\"Verse 1\\nVerse 2\"}]}}}]}}}";
        List<LyricLine> plainLines = client.parseLyricsJson(plain);
        assertFalse(plainLines.isEmpty());
        assertEquals(2, plainLines.size());
        assertEquals("Verse 2", plainLines.get(1).getText());
    }
}
