package com.nitsutech.poptube.innertube;

import com.nitsutech.poptube.model.HomeFeedResult;
import com.nitsutech.poptube.model.MediaItem;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class InnerTubeBrowseParserTest {

    @Test
    public void parsesChipsAndShelvesFromBrowseJson() {
        String sampleJson = "{"
                + "\"header\":{\"feedFilterChipBarRenderer\":{\"contents\":["
                + "  {\"chipCloudChipRenderer\":{\"text\":{\"runs\":[{\"text\":\"All\"}]},\"isSelected\":true}},"
                + "  {\"chipCloudChipRenderer\":{\"text\":{\"runs\":[{\"text\":\"Music\"}]},\"isSelected\":false,\"navigationEndpoint\":{\"browseEndpoint\":{\"params\":\"MUSIC_PARAMS\"}}}}"
                + "]}},"
                + "\"contents\":{\"shelfRenderer\":{\"title\":{\"simpleText\":\"Recommended\"},\"content\":{\"items\":["
                + "  {\"gridVideoRenderer\":{\"videoId\":\"dQw4w9WgXcQ\",\"title\":{\"simpleText\":\"Test Song\"},\"shortBylineText\":{\"runs\":[{\"text\":\"Test Channel\"}]},\"lengthText\":{\"simpleText\":\"3:33\"},\"shortViewCountText\":{\"simpleText\":\"1.5B views\"}}}"
                + "]}}}"
                + "}";

        InnerTubeBrowseParser parser = new InnerTubeBrowseParser();
        HomeFeedResult result = parser.parseBrowseResponse(sampleJson);

        assertEquals(2, result.getChips().size());
        assertEquals("All", result.getChips().get(0).getTitle());
        assertTrue(result.getChips().get(0).isSelected());
        assertEquals("MUSIC_PARAMS", result.getChips().get(1).getParams());

        assertEquals(1, result.getShelves().size());
        assertEquals("Recommended", result.getShelves().get(0).getTitle());
        MediaItem item = result.getShelves().get(0).getItems().get(0);
        assertEquals("dQw4w9WgXcQ", item.getVideoId());
        assertEquals("Test Song", item.getTitle());
        assertEquals("Test Channel", item.getChannelName());
        assertEquals("3:33", item.getDurationText());
    }

    @Test
    public void parsesSuggestQueriesArray() {
        String suggestJson = "[\"lofi\",[[\"lofi beats\",0],[\"lofi hip hop\",0]]]";
        InnerTubeBrowseParser parser = new InnerTubeBrowseParser();
        List<String> suggestions = parser.parseSearchSuggestions(suggestJson);
        assertEquals(2, suggestions.size());
        assertEquals("lofi beats", suggestions.get(0));
        assertEquals("lofi hip hop", suggestions.get(1));
    }

    @Test
    public void parsesShortsLockupAndFiltersOutLongVideos() {
        String searchJson = "{\"contents\":{\"items\":["
                + "{\"shortsLockupViewModel\":{\"entityId\":\"shorts-shelf-item-Nb-LqCfKjp8\",\"onTap\":{\"innertubeCommand\":{\"reelWatchEndpoint\":{\"videoId\":\"Nb-LqCfKjp8\"}}},\"overlayMetadata\":{\"primaryText\":{\"content\":\"Funny Short\"},\"secondRow\":{\"metadataParts\":[{\"text\":{\"content\":\"1.4M views\"}}]}}}},"
                + "{\"videoRenderer\":{\"videoId\":\"abc12345678\",\"title\":{\"simpleText\":\"11 Minute Regular Video\"},\"lengthText\":{\"simpleText\":\"11:39\"}}}"
                + "]}}";
        InnerTubeBrowseParser parser = new InnerTubeBrowseParser();
        List<MediaItem> parsed = parser.parseSearchResponse(searchJson);
        assertEquals(2, parsed.size());
        assertTrue(parsed.get(0).isShortForm());
        assertEquals("Nb-LqCfKjp8", parsed.get(0).getVideoId());
        assertEquals("Funny Short", parsed.get(0).getTitle());
        assertFalse(parsed.get(1).isShortForm());
        assertEquals(699L, parsed.get(1).getDurationSeconds());

        List<MediaItem> strictShorts = InnerTubeClient.filterStrictShorts(parsed);
        assertEquals(1, strictShorts.size());
        assertEquals("Nb-LqCfKjp8", strictShorts.get(0).getVideoId());
    }

    @Test
    public void parsesLockupViewModelWithDurationBadge() {
        String nextJson = "{\"contents\":{\"items\":[{\"lockupViewModel\":{"
                + "\"contentId\":\"Ko9n30s-3I0\","
                + "\"contentImage\":{\"thumbnailViewModel\":{\"image\":{\"sources\":[{\"url\":\"https://i.ytimg.com/vi/Ko9n30s-3I0/hqdefault.jpg\"}]},\"overlays\":[{\"thumbnailBottomOverlayViewModel\":{\"badges\":[{\"thumbnailBadgeViewModel\":{\"text\":\"43:18\"}}]}}]}},"
                + "\"metadata\":{\"lockupMetadataViewModel\":{\"title\":{\"content\":\"Retro Mix 80s\"},\"metadata\":{\"contentMetadataViewModel\":{\"metadataRows\":[{\"metadataParts\":[{\"text\":{\"content\":\"DJ Test\"}}]}]}}}}"
                + "}}]}}";
        InnerTubeBrowseParser parser = new InnerTubeBrowseParser();
        List<MediaItem> items = parser.parseSearchResponse(nextJson);
        assertEquals(1, items.size());
        assertEquals("Ko9n30s-3I0", items.get(0).getVideoId());
        assertEquals("43:18", items.get(0).getDurationText());
        assertEquals(2598L, items.get(0).getDurationSeconds());
        assertEquals("DJ Test", items.get(0).getChannelName());
    }
}
