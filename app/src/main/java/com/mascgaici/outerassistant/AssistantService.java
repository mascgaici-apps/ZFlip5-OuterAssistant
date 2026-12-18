package com.mascgaici.outerassistant;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import java.util.ArrayList;
import java.util.List;

public final class AssistantService extends AccessibilityService implements DisplayManager.DisplayListener {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static AssistantService instance;
    private DisplayManager displays;
    private WindowManager windows;
    private NotchBarView bar;
    private String geometrySignature = "";
    private final Runnable reconcileTask = this::reconcile;

    public static void requestRefresh(Context context) {
        AssistantService service = instance;
        if (service != null) MAIN.post(service::scheduleReconcile);
    }

    public static void performShortcut(int index) {
        AssistantService service = instance;
        if (service == null) return;
        switch (index) {
            case 0: service.performGlobalAction(GLOBAL_ACTION_BACK); break;
            case 1: service.performGlobalAction(GLOBAL_ACTION_HOME); break;
            case 2: service.performGlobalAction(GLOBAL_ACTION_RECENTS); break;
            case 3: service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); break;
            case 4: service.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); break;
            default: break;
        }
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        displays = getSystemService(DisplayManager.class);
        displays.registerDisplayListener(this, MAIN);
        scheduleReconcile();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }
    @Override public void onDisplayAdded(int displayId) { scheduleReconcile(); }
    @Override public void onDisplayRemoved(int displayId) { scheduleReconcile(); }
    @Override public void onDisplayChanged(int displayId) { scheduleReconcile(); }

    @Override public void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        scheduleReconcile();
    }

    private void scheduleReconcile() {
        MAIN.removeCallbacks(reconcileTask);
        MAIN.postDelayed(reconcileTask, 90);
    }

    private void reconcile() {
        if (instance != this) return;
        if (!new AssistantPrefs(this).enabled()) { removeBar(); return; }
        Display selected = chooseCoverDisplay();
        if (selected == null || selected.getState() != Display.STATE_ON) { removeBar(); return; }

        Point size = new Point();
        selected.getRealSize(size);
        int rotation = selected.getRotation();
        List<Rect> cutouts = readCutouts(selected);
        Rect lane = chooseCutoutLane(size.x, size.y, cutouts, getDisplayDensity(selected));
        if (lane == null) { removeBar(); return; }

        String signature = selected.getDisplayId() + ":" + size.x + "x" + size.y + ":" + rotation + ":" + lane.flattenToString();
        if (signature.equals(geometrySignature) && bar != null && bar.isAttachedToWindow()) return;

        removeBar();
        Context displayContext = createDisplayContext(selected);
        if (Build.VERSION.SDK_INT >= 30) displayContext = displayContext.createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);
        windows = displayContext.getSystemService(WindowManager.class);

        float density = displayContext.getResources().getDisplayMetrics().density;
        int margin = Math.max(2, Math.round(3 * density));
        int width = Math.min(Math.max(1, lane.width() - margin * 2), Math.round(300 * density));
        int height = Math.min(Math.max(1, lane.height() - margin * 2), Math.round(32 * density));
        if (width < Math.round(5 * 25 * density)) width = Math.max(1, lane.width() - margin * 2);
        int x = lane.centerX() - width / 2;
        int y = lane.centerY() - height / 2;

        bar = new NotchBarView(displayContext);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(width, height,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = x; lp.y = y;
        if (Build.VERSION.SDK_INT >= 30) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            lp.setFitInsetsTypes(0);
        }
        lp.setTitle("Z Flip5 外屏助手快捷栏");
        try { windows.addView(bar, lp); geometrySignature = signature; }
        catch (RuntimeException error) { bar = null; geometrySignature = ""; }
    }

    private Display chooseCoverDisplay() {
        Display[] all = displays.getDisplays();
        List<Display> candidates = new ArrayList<>();
        List<Integer> scores = new ArrayList<>();
        for (Display d : all) {
            if (d.getDisplayId() == Display.DEFAULT_DISPLAY || !d.isValid() || (d.getFlags() & Display.FLAG_PRIVATE) != 0) continue;
            Display.Mode mode = d.getMode();
            int w = mode.getPhysicalWidth(), h = mode.getPhysicalHeight();
            int shortSide = Math.min(w, h), longSide = Math.max(w, h);
            float ratio = shortSide / (float)Math.max(1, longSide);
            if (shortSide < 600 || longSide > 1100 || ratio < .70f || ratio > 1.0f || (long)w * h > 1_500_000L) continue;
            String name = d.getName() == null ? "" : d.getName().toLowerCase(java.util.Locale.ROOT);
            int score = (readCutouts(d).isEmpty() ? 0 : 2) + (name.contains("built-in") || name.contains("cover") || name.contains("内置") ? 1 : 0);
            candidates.add(d); scores.add(score);
        }
        if (candidates.isEmpty()) return null;
        int best = Integer.MIN_VALUE, index = -1; boolean tie = false;
        for (int i = 0; i < scores.size(); i++) {
            int score = scores.get(i);
            if (score > best) { best = score; index = i; tie = false; }
            else if (score == best) tie = true;
        }
        return tie ? null : candidates.get(index);
    }

    private List<Rect> readCutouts(Display display) {
        List<Rect> result = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                android.view.DisplayCutout cutout = display.getCutout();
                if (cutout != null) for (Rect rect : cutout.getBoundingRects()) result.add(new Rect(rect));
            } catch (RuntimeException ignored) { }
        }
        if (!result.isEmpty()) return result;
        try {
            Context dc = createDisplayContext(display);
            if (Build.VERSION.SDK_INT >= 30) {
                WindowManager wm = dc.createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null).getSystemService(WindowManager.class);
                WindowInsets insets = wm.getMaximumWindowMetrics().getWindowInsets();
                if (insets.getDisplayCutout() != null) for (Rect rect : insets.getDisplayCutout().getBoundingRects()) result.add(new Rect(rect));
            }
        } catch (RuntimeException ignored) { }
        return result;
    }

    private Rect chooseCutoutLane(int width, int height, List<Rect> cutouts, float density) {
        Rect best = null; long bestArea = -1;
        for (Rect c : cutouts) {
            if (c.top == 0 && c.height() < height / 3) {
                Rect left = new Rect(0, 0, c.left, c.height()), right = new Rect(c.right, 0, width, c.height());
                Rect chosen = left.width() >= right.width() ? left : right;
                if (laneUsable(chosen, density) && area(chosen) > bestArea) { best = chosen; bestArea = area(chosen); }
            }
            if (c.bottom >= height && c.height() < height / 3) {
                Rect left = new Rect(0, c.top, c.left, height), right = new Rect(c.right, c.top, width, height);
                Rect chosen = left.width() >= right.width() ? left : right;
                if (laneUsable(chosen, density) && area(chosen) > bestArea) { best = chosen; bestArea = area(chosen); }
            }
            if (c.left == 0 && c.width() < width / 3) {
                Rect top = new Rect(0, 0, c.width(), c.top), bottom = new Rect(0, c.bottom, c.width(), height);
                Rect chosen = top.height() >= bottom.height() ? top : bottom;
                if (laneUsable(chosen, density) && area(chosen) > bestArea) { best = chosen; bestArea = area(chosen); }
            }
            if (c.right >= width && c.width() < width / 3) {
                Rect top = new Rect(c.left, 0, c.width(), c.top), bottom = new Rect(c.left, c.bottom, c.width(), height);
                Rect chosen = top.height() >= bottom.height() ? top : bottom;
                if (laneUsable(chosen, density) && area(chosen) > bestArea) { best = chosen; bestArea = area(chosen); }
            }
        }
        return best;
    }

    private boolean laneUsable(Rect lane, float density) {
        return lane.width() >= Math.round(90 * density) && lane.height() >= Math.round(14 * density);
    }
    private long area(Rect rect) { return (long)rect.width() * rect.height(); }
    private float getDisplayDensity(Display display) {
        try { return createDisplayContext(display).getResources().getDisplayMetrics().density; }
        catch (RuntimeException e) { return getResources().getDisplayMetrics().density; }
    }
    private void removeBar() {
        if (bar != null && windows != null) {
            try { if (bar.isAttachedToWindow()) windows.removeViewImmediate(bar); } catch (RuntimeException ignored) { }
        }
        bar = null; geometrySignature = "";
    }
    @Override public void onDestroy() {
        MAIN.removeCallbacks(reconcileTask);
        if (displays != null) displays.unregisterDisplayListener(this);
        removeBar();
        if (instance == this) instance = null;
        super.onDestroy();
    }
}
