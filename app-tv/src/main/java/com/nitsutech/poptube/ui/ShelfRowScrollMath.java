package com.nitsutech.poptube.ui;

/**
 * Computes exact pixel scroll targets for YouTube TV horizontal shelf navigation:
 * - Index 0 focuses slot 0 (leftmost card) at scroll 0.
 * - Index 1 focuses slot 1 (2nd card) at scroll 0.
 * - Indices >= 2 keep the focused card locked in slot 1 while smoothly sliding cards left/right.
 * - Near the end of a non-extending shelf, scroll clamps at maxScrollPx so remaining cards
 *   fill the right edge and the cursor naturally reaches the last card.
 */
public final class ShelfRowScrollMath {

    private ShelfRowScrollMath() {
    }

    public static int computeDesiredScrollPx(
            int targetPos,
            int itemCount,
            int stridePx,
            int trailingGapPx,
            int viewportWidthPx
    ) {
        if (targetPos <= 1 || stridePx <= 0 || itemCount <= 1) {
            return 0;
        }
        int totalContentPx = Math.max(0, itemCount * stridePx - Math.max(0, trailingGapPx));
        int maxScrollPx = viewportWidthPx > 0 ? Math.max(0, totalContentPx - viewportWidthPx) : Integer.MAX_VALUE;
        int idealScrollPx = (targetPos - 1) * stridePx;
        return Math.min(idealScrollPx, maxScrollPx);
    }
}
