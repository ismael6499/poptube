package com.nitsutech.poptube.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ShelfRowScrollMathTest {

    @Test
    public void keepsCursorInFirstTwoSlotsUntilRowReachesRightEnd() {
        int stride = 258;
        int gap = 14;
        int viewport = 980; // ~3.8 cards fit on screen
        int count = 8;

        // Index 0 sits at slot 0, index 1 sits at slot 1 without scrolling
        assertEquals(0, ShelfRowScrollMath.computeDesiredScrollPx(0, count, stride, gap, viewport));
        assertEquals(0, ShelfRowScrollMath.computeDesiredScrollPx(1, count, stride, gap, viewport));

        // Indices 2..5 stay anchored in slot 1 while row scrolls one card per tap
        assertEquals(stride, ShelfRowScrollMath.computeDesiredScrollPx(2, count, stride, gap, viewport));
        assertEquals(2 * stride, ShelfRowScrollMath.computeDesiredScrollPx(3, count, stride, gap, viewport));
        assertEquals(3 * stride, ShelfRowScrollMath.computeDesiredScrollPx(4, count, stride, gap, viewport));
        assertEquals(4 * stride, ShelfRowScrollMath.computeDesiredScrollPx(5, count, stride, gap, viewport));

        // Near end (indices 6 and 7), scroll clamps at maxScrollPx so no blank gap appears on right
        int expectedMaxScroll = (count * stride - gap) - viewport;
        int scrollAt6 = ShelfRowScrollMath.computeDesiredScrollPx(6, count, stride, gap, viewport);
        int scrollAt7 = ShelfRowScrollMath.computeDesiredScrollPx(7, count, stride, gap, viewport);
        assertEquals(expectedMaxScroll, scrollAt6);
        assertEquals(expectedMaxScroll, scrollAt7);
        assertTrue(scrollAt6 < 5 * stride);
    }
}
