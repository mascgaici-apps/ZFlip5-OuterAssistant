package io.github.flipcover.controls;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class AppDockPlacementTest {
    @Test public void insertsAtTheChosenGapWithoutChangingInput() {
        List<String> pins = List.of("a", "b");
        assertEquals(List.of("c", "a", "b"), AppDockPlacement.insert(pins, "c", 0));
        assertEquals(List.of("a", "c", "b"), AppDockPlacement.insert(pins, "c", 1));
        assertEquals(List.of("a", "b", "c"), AppDockPlacement.insert(pins, "c", 2));
        assertEquals(List.of("a", "b"), pins);
        assertEquals(List.of("a"), AppDockPlacement.insert(List.of(), "a", 0));
    }
    @Test public void tenPinnedAppsReorderWithoutDuplicates() {
        List<String> pins = List.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "j");
        assertEquals(List.of("j", "a", "b", "c", "d", "e", "f", "g", "h", "i"), AppDockPlacement.insert(pins, "j", 0));
        assertEquals(List.of("b", "c", "d", "e", "f", "g", "h", "i", "j", "a"), AppDockPlacement.insert(pins, "a", 9));
        assertEquals(pins, AppDockPlacement.insert(pins, "e", 4));
    }
    @Test public void tenPinnedAppsNeverEvictAnUnrelatedApp() {
        List<String> pins = List.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "j");
        assertThrows(IllegalArgumentException.class, () -> AppDockPlacement.insert(pins, "k", 1));
        assertEquals(pins, AppDockPlacement.insert(pins, "a", 0));
    }
    @Test public void existingNinePinsAcceptTenthAtEveryGap() {
        List<String> pins = List.of("a", "b", "c", "d", "e", "f", "g", "h", "i");
        for (int index = 0; index <= 9; index++) { List<String> next = AppDockPlacement.insert(pins, "j", index); assertEquals(10, next.size()); assertEquals("j", next.get(index)); List<String> old = new java.util.ArrayList<>(next); old.remove("j"); assertEquals(pins, old); }
    }
    @Test public void invalidDropCannotBecomeAnAppend() {
        assertThrows(IllegalArgumentException.class, () -> AppDockPlacement.insert(List.of("a"), "b", -1));
        assertThrows(IllegalArgumentException.class, () -> AppDockPlacement.insert(List.of("a"), "b", 2));
    }
    @Test public void pinMovesOwnershipOutOfFolderAndUnpinReturnsToDesktop() {
        AppWorkspaceLayout base = AppWorkspaceLayout.sequential(List.of("a", "b", "c")).create(List.of("a", "b"), "工具", 0);
        AppWorkspaceLayout pinned = AppDockPlacement.workspace(base, List.of(), List.of("a"), false);
        assertFalse(pinned.apps().contains("a")); assertTrue(pinned.folders().isEmpty()); assertEquals(2, pinned.apps().size());
        AppWorkspaceLayout returned = AppDockPlacement.workspace(pinned, List.of("a"), List.of(), false);
        assertEquals(base.apps(), returned.apps()); assertNull(returned.parent("a")); assertTrue(returned.slot("a") >= 0);
        assertNotNull(base.parent("a"));
    }
    @Test public void reorderingPinsDoesNotChangeDesktopAndPackingStaysValid() {
        AppWorkspaceLayout base = AppWorkspaceLayout.sequential(List.of("a", "b", "c", "d"));
        AppWorkspaceLayout pinned = AppDockPlacement.workspace(base, List.of(), List.of("a", "c"), true);
        assertEquals(pinned.compact(), pinned);
        assertEquals(pinned, AppDockPlacement.workspace(pinned, List.of("a", "c"), List.of("c", "a"), true));
    }
}
