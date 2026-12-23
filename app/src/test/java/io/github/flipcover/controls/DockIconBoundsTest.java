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
        assertEquals(23, small.width());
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
    @Test public void oddPixelBoundsRemainSquare() {
        DockGeometry.Box b = DockGeometry.dockIconBounds(false, true,
            box(0, 0, 81, 44), box(0, 5, 81, 23), 81, 24, 100, 8);
        assertEquals(24, b.width());
        assertEquals(24, b.height());
        assertEquals(28, b.x());
    }
}
