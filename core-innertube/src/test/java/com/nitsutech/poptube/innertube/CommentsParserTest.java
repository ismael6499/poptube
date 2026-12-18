package com.nitsutech.poptube.innertube;

import com.nitsutech.poptube.model.VideoComment;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class CommentsParserTest {

    @Test
    public void findsCommentsContinuationTokenEvenFarFromTargetId() {
        StringBuilder padding = new StringBuilder();
        for (int i = 0; i < 600; i++) {
            padding.append("x");
        }
        String json = "{\"contents\":{\"twoColumnWatchNextResults\":{\"results\":{\"results\":{\"contents\":["
                + "{\"itemSectionRenderer\":{\"contents\":[{\"continuationItemRenderer\":{\"continuationEndpoint\":{"
                + "\"continuationCommand\":{\"token\":\"TOKEN_FAR_COMMENTS_123\"}}}}],"
                + "\"extraPadding\":\"" + padding + "\","
                + "\"sectionIdentifier\":\"comment-item-section\",\"targetId\":\"comments-section\"}}"
                + "]}}}}}";

        InnerTubeClient client = new InnerTubeClient();
        String token = client.findCommentsContinuation(json);
        assertEquals("TOKEN_FAR_COMMENTS_123", token);
    }

    @Test
    public void parsesBothModernEntityAndLegacyCommentThreads() {
        String json = "{\"frameworkUpdates\":{\"entityBatchUpdate\":{\"mutations\":[{\"payload\":{\"commentEntityPayload\":{"
                + "\"properties\":{\"content\":{\"content\":\"Great video!\"},\"publishedTime\":\"2 days ago\"},"
                + "\"author\":{\"displayName\":\"@agustin\"},"
                + "\"toolbar\":{\"likeCountNotliked\":\"42\"}"
                + "}}}]}},"
                + "\"onResponseReceivedEndpoints\":[{\"appendContinuationItemsAction\":{\"continuationItems\":[{\"commentThreadRenderer\":{\"comment\":{\"commentRenderer\":{"
                + "\"authorText\":{\"simpleText\":\"@legacyUser\"},"
                + "\"publishedTimeText\":{\"runs\":[{\"text\":\"1 week ago\"}]},"
                + "\"contentText\":{\"runs\":[{\"text\":\"Nice audio fix\"}]},"
                + "\"voteCount\":{\"simpleText\":\"7\"}"
                + "}}}}]}}]}";

        InnerTubeClient client = new InnerTubeClient();
        List<VideoComment> comments = new ArrayList<>();
        client.parseCommentThreads(json, comments);
        assertEquals(2, comments.size());
        assertEquals("@agustin", comments.get(0).getAuthorName());
        assertEquals("Great video!", comments.get(0).getText());
        assertEquals("42", comments.get(0).getLikeCountText());
        assertEquals("@legacyUser", comments.get(1).getAuthorName());
        assertEquals("Nice audio fix", comments.get(1).getText());
    }
}
