package com.nitsutech.poptube.innertube;

import com.nitsutech.poptube.model.HomeFeedResult;
import com.nitsutech.poptube.model.MediaItem;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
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
}
