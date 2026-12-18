package io.github.flipcover.controls;

import android.content.Context;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.view.Display;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Displays {
    public static List<Display> all(Context context) {
        DisplayManager manager = context.getSystemService(DisplayManager.class);
        List<Display> result = new ArrayList<>();
        for (Display display : manager.getDisplays()) result.add(display);
        // Samsung's cover may be addressable but absent from getDisplays while folded.
        for (int id = 1; id <= 12; id++) {
            Display display = manager.getDisplay(id);
            if (display != null && result.stream().noneMatch(d -> d.getDisplayId() == display.getDisplayId())) result.add(display);
        }
        result.sort(Comparator.comparingInt(Display::getDisplayId));
        return result;
    }
    public static Display selected(Context context, Prefs prefs) {
        DisplayManager manager = context.getSystemService(DisplayManager.class);
        // On the SM-F731 family, display 1 is the documented cover-panel slot.
        // Prefer it before generic scoring so a second candidate with the same
        // name/cutout score cannot make the real cover disappear from auto-selection.
        Display samsungCover = manager.getDisplay(1);
        if (isPreferredSamsungCover(android.os.Build.MANUFACTURER, android.os.Build.MODEL,
                samsungCover != null && samsungCover.isValid(),
                samsungCover == null ? 0 : SafeAreaManager.physicalSize(samsungCover).x,
                samsungCover == null ? 0 : SafeAreaManager.physicalSize(samsungCover).y)) {
            return samsungCover;
        }
        if (prefs.displayId() > 0) {
            Display display = manager.getDisplay(prefs.displayId());
            return display != null && display.isValid() ? display : null;
        }
        List<Display> candidates = new ArrayList<>();
        List<Integer> scores = new ArrayList<>();
        for (Display display : all(context)) {
            if (display.getDisplayId() == 0 || !display.isValid()) continue;
            // The SM-F731N special cover panel can be exposed by Samsung as FLAG_PRIVATE.
            // Permit only its known outer-panel identity/physical mode; keep excluding
            // unrelated private virtual displays on every other device.
            Point mode = SafeAreaManager.physicalSize(display);
            boolean privateCover = (display.getFlags() & Display.FLAG_PRIVATE) != 0
                    && allowPrivateCoverDisplay(android.os.Build.MANUFACTURER,
                    android.os.Build.MODEL, display.getDisplayId(), mode.x, mode.y);
            if ((display.getFlags() & Display.FLAG_PRIVATE) != 0 && !privateCover) continue;
            // Samsung may double getRealSize() inside a compatibility-scaled Activity.
            // Identify hardware by its physical mode, never by an app's adjusted geometry.
            if (!coverSize(mode.x, mode.y)) continue;
            String name = display.getName().toLowerCase(java.util.Locale.ROOT);
            candidates.add(display);
            scores.add(selectionScore(name, SafeAreaManager.cutout(display) != null));
        }
        int[] values = new int[scores.size()];
        for (int i = 0; i < scores.size(); i++) values[i] = scores.get(i);
        int winner = uniqueBestIndex(values);
        return winner < 0 ? null : candidates.get(winner);
    }
    static boolean isPreferredSamsungCover(String manufacturer, String model, boolean valid,
                                            int width, int height) {
        return valid && manufacturer != null && manufacturer.equalsIgnoreCase("samsung")
                && model != null && model.toUpperCase(java.util.Locale.ROOT).startsWith("SM-F731")
                && coverSize(width, height);
    }
    static boolean allowPrivateCoverDisplay(String manufacturer, String model, int displayId,
                                            int width, int height) {
        return manufacturer != null && manufacturer.equalsIgnoreCase("samsung")
                && model != null && model.toUpperCase(java.util.Locale.ROOT).startsWith("SM-F731")
                && displayId == 1 && coverSize(width, height);
    }
    static int selectionScore(String displayName, boolean hasCutout) {
        String name = displayName == null ? "" : displayName.toLowerCase(java.util.Locale.ROOT);
        int score = hasCutout ? 2 : 0;
        if (name.contains("built-in") || name.contains("内置") || name.contains("cover")) score++;
        return score;
    }
    static boolean coverSize(int width, int height) {
        if (width <= 0 || height <= 0) return false;
        float ratio = width / (float) height;
        return ratio >= .7 && ratio <= 1.4 && (long) width * height <= 1_500_000;
    }
    static int uniqueBestIndex(int[] scores) {
        if (scores == null || scores.length == 0) return -1;
        int best = Integer.MIN_VALUE;
        int bestIndex = -1;
        boolean tied = false;
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] > best) {
                best = scores[i];
                bestIndex = i;
                tied = false;
            } else if (scores[i] == best) {
                tied = true;
            }
        }
        return tied ? -1 : bestIndex;
    }
    /** Full selection trace for the single-device diagnostics export. */
    public static String selectionDiagnostics(Context context, Prefs prefs) {
        DisplayManager manager = context.getSystemService(DisplayManager.class);
        StringBuilder out = new StringBuilder("显示器选择诊断：manufacturer=")
                .append(android.os.Build.MANUFACTURER).append(", model=").append(android.os.Build.MODEL)
                .append(", savedDisplayId=").append(prefs.displayId()).append('\n');
        Display preferred = manager.getDisplay(1);
        Point preferredMode = preferred == null ? new Point() : SafeAreaManager.physicalSize(preferred);
        out.append("display1 preferredCandidate=").append(isPreferredSamsungCover(
                android.os.Build.MANUFACTURER, android.os.Build.MODEL,
                preferred != null && preferred.isValid(), preferredMode.x, preferredMode.y))
                .append(", exists=").append(preferred != null);
        if (preferred != null) out.append(", valid=").append(preferred.isValid())
                .append(", state=").append(preferred.getState())
                .append(", flags=0x").append(Integer.toHexString(preferred.getFlags()))
                .append(", mode=").append(preferredMode.x).append('x').append(preferredMode.y)
                .append(", densityDpi=").append(context.createDisplayContext(preferred).getResources().getDisplayMetrics().densityDpi);
        out.append('\n');
        for (Display display : all(context)) {
            Point mode = SafeAreaManager.physicalSize(display);
            boolean privateFlag = (display.getFlags() & Display.FLAG_PRIVATE) != 0;
            boolean privateAllowed = allowPrivateCoverDisplay(android.os.Build.MANUFACTURER,
                    android.os.Build.MODEL, display.getDisplayId(), mode.x, mode.y);
            boolean acceptedSize = coverSize(mode.x, mode.y);
            out.append("candidate id=").append(display.getDisplayId())
                    .append(", valid=").append(display.isValid())
                    .append(", state=").append(display.getState())
                    .append(", flags=0x").append(Integer.toHexString(display.getFlags()))
                    .append(", private=").append(privateFlag)
                    .append(", privateAllowed=").append(privateAllowed)
                    .append(", sizeAllowed=").append(acceptedSize)
                    .append(", mode=").append(mode.x).append('x').append(mode.y)
                    .append(", densityDpi=").append(context.createDisplayContext(display).getResources().getDisplayMetrics().densityDpi)
                    .append(", name=").append(display.getName()).append('\n');
        }
        Display selected = selected(context, prefs);
        out.append("selected=").append(selected == null ? "null" : selected.getDisplayId() + ":" + selected.getName());
        return out.append('\n').toString();
    }
    public static String describe(Display display) {
        Point size = SafeAreaManager.rawDisplaySize(display);
        return "屏幕 " + display.getDisplayId() + " · " + size.x + "×" + size.y + " · " + SafeAreaManager.rotation(display) * 90 + "° · " + display.getName();
    }
}
