package io.github.flipcover.controls;

import org.junit.Test;
import static org.junit.Assert.*;

public class CoverDisplayContextTest {
    @Test public void correctsOnlyTheKnownLowDensityFlipCoverDisplay() {
        assertEquals(340, CoverDisplayContext.targetDensityDpi("samsung", "SM-F731N", 1, 748, 720, 107));
        assertEquals(340, CoverDisplayContext.targetDensityDpi("samsung", "SM-F7310", 1, 748, 720, 107));
    }
    @Test public void reportedSystemDensityDoesNotNeedTheAppFallback() {
        assertEquals(340, CoverDisplayContext.targetDensityDpi("samsung", "SM-F731N", 1, 748, 720, 107));
        assertEquals(0, CoverDisplayContext.targetDensityDpi("samsung", "SM-F731N", 1, 748, 720, 340));
    }
        assertEquals(0, CoverDisplayContext.targetDensityDpi("samsung", "SM-F731N", 0, 1080, 2640, 480));
        assertEquals(0, CoverDisplayContext.targetDensityDpi("google", "SM-F731N", 1, 748, 720, 107));
        assertEquals(0, CoverDisplayContext.targetDensityDpi("samsung", "SM-S928B", 1, 748, 720, 107));
        assertEquals(0, CoverDisplayContext.targetDensityDpi("samsung", "SM-F731N", 2, 748, 720, 107));
    }
    @Test public void leavesNormalDensityOrUnmatchedModesUntouched() {
        assertEquals(0, CoverDisplayContext.targetDensityDpi("samsung", "SM-F731N", 1, 748, 720, 320));
        assertEquals(0, CoverDisplayContext.targetDensityDpi("samsung", "SM-F731N", 1, 1080, 1920, 107));
        assertEquals(0, CoverDisplayContext.targetDensityDpi("samsung", "SM-F731N", 1, 748, 720, 0));
    }
}
