package com.nitsutech.poptube.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NavigationStackTest {

    @Test
    public void backPopsVisitedTabsAndOnlyExitsAtRootHome() {
        NavigationStack stack = new NavigationStack();
        assertTrue(stack.isAtRoot());
        assertEquals(NavigationStack.Section.HOME, stack.getCurrent());

        stack.navigateTo(NavigationStack.Section.SEARCH);
        stack.navigateTo(NavigationStack.Section.MUSIC);
        stack.navigateTo(NavigationStack.Section.SETTINGS);

        assertFalse(stack.isAtRoot());
        assertEquals(NavigationStack.Section.MUSIC, stack.popBack());
        assertEquals(NavigationStack.Section.SEARCH, stack.popBack());
        assertEquals(NavigationStack.Section.HOME, stack.popBack());
        assertTrue(stack.isAtRoot());
        assertNull(stack.popBack());
    }
}
