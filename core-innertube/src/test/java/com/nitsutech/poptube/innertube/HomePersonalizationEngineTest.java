package com.nitsutech.poptube.innertube;

import com.nitsutech.poptube.model.MediaItem;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HomePersonalizationEngineTest {

    @Test
    public void buildsDynamicClustersPurelyFromUserSignalsWithoutHardcoding() {
        HomePersonalizationEngine engine = new HomePersonalizationEngine();

        MediaItem h1 = new MediaItem();
        h1.setVideoId("vid_h1");
        h1.setTitle("Hand-cut Dovetail Woodworking Joinery Guide");
        h1.setChannelName("Workshop Craft");
        h1.setChannelId("UCwork1");

        MediaItem h2 = new MediaItem();
        h2.setVideoId("vid_h2");
        h2.setTitle("Woodworking Chisel Sharpening Technique");
        h2.setChannelName("Workshop Craft");
        h2.setChannelId("UCwork1");

        MediaItem likedJazz = new MediaItem();
        likedJazz.setVideoId("vid_l1");
        likedJazz.setTitle("Midnight Blue Trio Session");
        likedJazz.setChannelName("Blue Note Session");
        likedJazz.setChannelId("UCjazz1");
        likedJazz.setMusicItem(true);

        HomePersonalizationEngine.VideoSignal sigLiked = new HomePersonalizationEngine.VideoSignal(
                likedJazz,
                "10",
                Arrays.asList("acoustic jazz", "piano trio", "improvisation"),
                Arrays.asList("https://en.wikipedia.org/wiki/Jazz")
        );

        MediaItem likedF1 = new MediaItem();
        likedF1.setVideoId("vid_l2");
        likedF1.setTitle("Telemetry Breakdown at Suzuka");
        likedF1.setChannelName("Trackside Lab");
        likedF1.setChannelId("UCf1Lab");

        HomePersonalizationEngine.VideoSignal sigF1 = new HomePersonalizationEngine.VideoSignal(
                likedF1,
                "17",
                Arrays.asList("formula 1", "aerodynamics"),
                Arrays.asList("https://en.wikipedia.org/wiki/Formula_One")
        );

        Map<String, String> dynamicCats = new HashMap<>();
        dynamicCats.put("10", "Music");
        dynamicCats.put("17", "Sports");

        List<HomePersonalizationEngine.ChannelSignal> channels = engine.rankTopChannels(
                Arrays.asList(h1, h2),
                Arrays.asList(sigLiked, sigF1),
                Collections.singletonList(new HomePersonalizationEngine.ChannelSubscriptionInfo(
                        "UCwork1", "Workshop Craft", "https://example.com/a.jpg")),
                10
        );

        assertFalse(channels.isEmpty());
        assertEquals("Workshop Craft", channels.get(0).channelName);

        List<HomePersonalizationEngine.TopicCluster> clusters = engine.buildTopicClusters(
                Arrays.asList(h1, h2),
                Arrays.asList("sourdough bread fermentation", "formula 1 telemetry"),
                Arrays.asList(sigLiked, sigF1),
                Collections.emptyList(),
                channels,
                dynamicCats,
                0
        );

        assertFalse(clusters.isEmpty());
        boolean foundWoodworking = false;
        boolean foundSourdough = false;
        boolean foundMusicTopic = false;
        for (HomePersonalizationEngine.TopicCluster tc : clusters) {
            String lbl = tc.displayLabel.toLowerCase();
            if (lbl.contains("woodworking")) foundWoodworking = true;
            if (lbl.contains("sourdough")) foundSourdough = true;
            if (tc.musicTopic) foundMusicTopic = true;
        }
        assertTrue("Expected woodworking from history", foundWoodworking);
        assertTrue("Expected sourdough from searches", foundSourdough);
        assertTrue("Expected music cluster marked as musicTopic", foundMusicTopic);

        List<MediaItem> exploreCards = engine.buildExploreTopicCards(
                clusters,
                Collections.singletonList("sourdough bread fermentation"),
                0
        );
        assertFalse(exploreCards.isEmpty());
        assertEquals(MediaItem.CardKind.TOPIC_SEARCH, exploreCards.get(0).getCardKind());
    }

    @Test
    public void filtersGenericFillerWordsAndOneOffTitleTokens() {
        HomePersonalizationEngine engine = new HomePersonalizationEngine();

        MediaItem m1 = new MediaItem();
        m1.setVideoId("vid_g1");
        m1.setTitle("Hidden Amazing Secret Things Nobody Tells You");
        m1.setChannelName("Joe Daily");

        HomePersonalizationEngine.VideoSignal sigGeneric = new HomePersonalizationEngine.VideoSignal(
                m1,
                "22",
                Arrays.asList("lifestyle", "viral", "hidden"),
                Arrays.asList("https://en.wikipedia.org/wiki/Lifestyle_(sociology)")
        );

        List<HomePersonalizationEngine.TopicCluster> clusters = engine.buildTopicClusters(
                Collections.singletonList(m1),
                Collections.emptyList(),
                Collections.singletonList(sigGeneric),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyMap(),
                0
        );

        for (HomePersonalizationEngine.TopicCluster tc : clusters) {
            String low = tc.displayLabel.toLowerCase();
            assertFalse("Unexpected generic topic: " + low,
                    low.equals("lifestyle") || low.equals("viral") || low.equals("hidden") || low.equals("joe"));
        }
    }
}
