package com.nitsutech.poptube.innertube;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.nitsutech.poptube.model.AccountProfile;
import com.nitsutech.poptube.model.OAuthClientConfig;
import com.nitsutech.poptube.model.VideoComment;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Unit tests for Milestone 2 comments parsing and OAuth account models.
 */
public class AccountAndCommentsTest {

    @Test
    public void testFindCommentsContinuationToken() {
        InnerTubeClient client = new InnerTubeClient();
        String mockNext = "{\"engagementPanels\":[{\"sectionListRenderer\":{\"contents\":[{\"continuationItemRenderer\":{\"continuationEndpoint\":{\"continuationCommand\":{\"token\":\"Eg0SC2FiY2RlZmdoaWprGAYyAhAA\",\"request\":\"CONTINUATION_REQUEST_TYPE_WATCH_NEXT\"}},\"targetId\":\"comments-section\"}}]}}]}";
        assertEquals("Eg0SC2FiY2RlZmdoaWprGAYyAhAA", client.findCommentsContinuation(mockNext));
    }

    @Test
    public void testParseCommentThreadsEntityPayload() {
        InnerTubeClient client = new InnerTubeClient();
        String mockComments = "{\"frameworkUpdates\":{\"entityBatchUpdate\":{\"mutations\":[{\"payload\":{\"commentEntityPayload\":{\"properties\":{\"content\":{\"content\":\"Excelente app TV!\"},\"publishedTimeText\":\"2 days ago\"},\"author\":{\"displayName\":\"@AgustinTV\"},\"toolbar\":{\"likeCountNotliked\":\"42\"}}}}]}}}";
        List<VideoComment> list = new ArrayList<>();
        client.parseCommentThreads(mockComments, list);
        assertEquals(1, list.size());
        assertEquals("@AgustinTV", list.get(0).getAuthorName());
        assertEquals("Excelente app TV!", list.get(0).getText());
        assertEquals("42", list.get(0).getLikeCountText());
    }

    @Test
    public void testAccountProfileTokenExpiryAndOAuthConfig() {
        OAuthClientConfig empty = new OAuthClientConfig();
        assertFalse(empty.isConfigured());

        OAuthClientConfig configured = new OAuthClientConfig("12345.apps.googleusercontent.com", "");
        assertTrue(configured.isConfigured());

        AccountProfile profile = new AccountProfile();
        profile.setAccessToken("tok_abc");
        profile.setExpiresAtMs(System.currentTimeMillis() + 3600_000L);
        assertFalse(profile.isTokenExpired());

        profile.setExpiresAtMs(System.currentTimeMillis() + 10_000L);
        assertTrue(profile.isTokenExpired());
    }

    @Test
    public void testDataApiDurationAndUploadsHelpers() {
        assertEquals(3750L, InnerTubeClient.parseIsoDurationSeconds("PT1H2M30S"));
        assertEquals(309L, InnerTubeClient.parseIsoDurationSeconds("PT5M9S"));
        assertEquals(42L, InnerTubeClient.parseIsoDurationSeconds("PT42S"));
        assertEquals("1:02:30", InnerTubeClient.formatDurationText(3750L));
        assertEquals("5:09", InnerTubeClient.formatDurationText(309L));
        assertEquals("0:42", InnerTubeClient.formatDurationText(42L));
        assertEquals("UUuAXFkgsw1L7xaCfnd5JJOw", InnerTubeClient.toUploadsPlaylistId("UCuAXFkgsw1L7xaCfnd5JJOw"));
        assertEquals("", InnerTubeClient.toUploadsPlaylistId("PL1234"));
    }
}
