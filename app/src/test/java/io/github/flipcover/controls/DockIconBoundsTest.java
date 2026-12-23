package io.github.flipcover.controls;

import org.junit.Test;
import static org.junit.Assert.*;

public class DockIconBoundsTest {
    private static DockGeometry.Box box(int x, int y, int w, int h) {
        return new DockGeometry.Box(x, y, w, h);
    }
    @Test public void horizontalGrowthStaysInsideTouchSlot() {
        DockGeometry.Box touch = box(0, 0, 80, 44), icons = box(0, 5, 80, 23);
        DockGeometry.Box small = DockGeometry.dockIconBounds(false, true, touch, icons, 80, 23, 100, 8);
        DockGeometry.Box large = DockGeometry.dockIconBounds(false, true, touch, icons, 80, 40, 100, 8);
        assertEquals(24, small.width());
        assertTrue(large.width() > small.width());
        assertEquals(large.width(), large.height());
        assertTrue(large.y() >= 5);
        assertTrue(large.bottom() <= 44);
    }
    @Test public void oppositeEdgesKeepHandleSideClear() {
        DockGeometry.Box touch = box(0, 0, 44, 80), icons = box(16, 0, 23, 80);
        DockGeometry.Box b = DockGeometry.dockIconBounds(true, false, touch, icons, 80, 46, 100, 8);
        assertTrue(b.x() >= 0);
        assertTrue(b.right() <= 39);
        assertEquals(b.width(), b.height());
    }
    @Test public void newSeventyPercentMatchesLegacySeventyFivePercentSize() {
        DockGeometry.Box touch = box(0, 0, 80, 60), icons = box(0, 5, 80, 23);
        DockGeometry.Box at70 = DockGeometry.dockIconBounds(false, true, touch, icons, 80, 23, 70, 8);
        DockGeometry.Box at100 = DockGeometry.dockIconBounds(false, true, touch, icons, 80, 23, 100, 8);
        DockGeometry.Box at150 = DockGeometry.dockIconBounds(false, true, touch, icons, 80, 23, 150, 8);
        assertEquals(Math.round(23 * 75 / 100f), at70.width());
        assertTrue(at100.width() > at70.width());
        assertTrue(at150.width() > at100.width());
        assertEquals(at150.width(), at150.height());
    }
    @Test public void maximumScaleNeverCrossesItsOwnShortcutSlot() {
        DockGeometry.Box touch = box(0, 0, 80, 48), icons = box(0, 5, 80, 38);
        DockGeometry.Box at100 = DockGeometry.dockIconBounds(false, false, touch, icons, 80, 23, 100, 12);
        DockGeometry.Box at150 = DockGeometry.dockIconBounds(false, false, touch, icons, 80, 23, 150, 12);
        assertTrue(at150.width() > at100.width());
        assertTrue(at150.width() <= 38);
        assertEquals(at150.width(), at150.height());
        // Horizontal docks return x along the slot and y across the artwork lane.
        assertTrue(at150.y() >= 0);
        assertTrue(at150.bottom() <= 43);
    }
    @Test public void oddPixelBoundsRemainSquare() {
        DockGeometry.Box b = DockGeometry.dockIconBounds(false, true,
            box(0, 0, 81, 44), box(0, 5, 81, 23), 81, 24, 100, 8);
        assertEquals(25, b.width());
        assertEquals(25, b.height());
        assertEquals(28, b.x());
    }
}
