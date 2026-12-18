package io.github.flipcover.controls;

import org.junit.Test;
import static org.junit.Assert.*;

public class DisplaysTest {
    @Test public void physicalCoverModePassesButSamsungAdjustedSizeWouldRejectIt() {
        assertTrue(Displays.coverSize(748, 720));
        assertTrue(Displays.coverSize(720, 748));
        assertFalse(Displays.coverSize(1496, 1440));
        assertFalse(Displays.coverSize(1440, 1496));
    }
    @Test public void preferredSamsungCoverIsLimitedToValidF731CoverGeometry() {
        assertTrue(Displays.isPreferredSamsungCover("samsung", "SM-F731N", true, 748, 720));
        assertTrue(Displays.isPreferredSamsungCover("Samsung", "SM-F7310", true, 720, 748));
        assertFalse(Displays.isPreferredSamsungCover("samsung", "SM-F731N", false, 748, 720));
        assertFalse(Displays.isPreferredSamsungCover("samsung", "SM-F731N", true, 1080, 2640));
        assertFalse(Displays.isPreferredSamsungCover("google", "SM-F731N", true, 748, 720));
        assertFalse(Displays.isPreferredSamsungCover("samsung", "SM-F721B", true, 748, 720));
    }
    @Test public void privateCoverExceptionIsLimitedToSamsungF731OuterPanel() {
        assertTrue(Displays.allowPrivateCoverDisplay("samsung", "SM-F731N", 1, 748, 720));
        assertTrue(Displays.allowPrivateCoverDisplay("Samsung", "SM-F7310", 1, 720, 748));
        assertFalse(Displays.allowPrivateCoverDisplay("samsung", "SM-F731N", 0, 748, 720));
        assertFalse(Displays.allowPrivateCoverDisplay("samsung", "SM-F731N", 2, 748, 720));
        assertFalse(Displays.allowPrivateCoverDisplay("samsung", "SM-F731N", 1, 1080, 2640));
        assertFalse(Displays.allowPrivateCoverDisplay("google", "SM-F731N", 1, 748, 720));
        assertFalse(Displays.allowPrivateCoverDisplay("samsung", "SM-F721B", 1, 748, 720));
    }
    @Test public void autoSelectionAcceptsAValidCoverWithoutNameOrCutoutHints() {
        assertEquals(0, Displays.selectionScore("Display 2", false));
        assertEquals(1, Displays.selectionScore("Built-in display", false));
        assertEquals(2, Displays.selectionScore("Display 2", true));
        assertEquals(3, Displays.selectionScore("Cover display", true));
    }
    @Test public void identifyingPhysicalModesRetainsPhoneAndLargeScreenExclusion() {
        assertFalse(Displays.coverSize(1080, 1920));
        assertFalse(Displays.coverSize(1080, 2640));
        assertFalse(Displays.coverSize(1920, 1080));
        assertFalse(Displays.coverSize(2000, 2000));
        assertFalse(Displays.coverSize(0, 720));
    }
    @Test public void automaticSelectionRejectsAmbiguousTopCandidates() {
        assertEquals(0, Displays.uniqueBestIndex(new int[]{0}));
        assertEquals(1, Displays.uniqueBestIndex(new int[]{0, 3, 1}));
        assertEquals(-1, Displays.uniqueBestIndex(new int[]{2, 2}));
        assertEquals(-1, Displays.uniqueBestIndex(new int[]{0, 1, 1, 0}));
        assertEquals(2, Displays.uniqueBestIndex(new int[]{1, 2, 3, 2}));
        assertEquals(-1, Displays.uniqueBestIndex(new int[]{}));
        assertEquals(-1, Displays.uniqueBestIndex(null));
    }
}
