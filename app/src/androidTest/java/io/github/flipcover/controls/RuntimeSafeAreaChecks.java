package io.github.flipcover.controls;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.ContextThemeWrapper;
import android.view.DisplayCutout;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

/** Real WindowInsets and View measurement; admitted only by the disposable-emulator runner. */
final class RuntimeSafeAreaChecks {
    private static final String[] FLAGS = {"status_enabled", "panel_media", "panel_blur"};
    private final Instrumentation test;
    private int assertions, cases;
    private File directory;
    private RuntimeSafeAreaChecks(Instrumentation test) { this.test = test; }
    static String run(Instrumentation test) throws Exception { return new RuntimeSafeAreaChecks(test).run(); }
    private String run() throws Exception {
        Activity activity = test.startActivitySync(new Intent(test.getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        SharedPreferences data = new Prefs(activity).data; Map<String, ?> before = data.getAll();
        directory = new File(activity.getFilesDir(), "runtime-safe-area");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new java.io.IOException("Cannot create runtime-safe-area");
        try {
            test.runOnMainSync(() -> {
                Configuration config = new Configuration(activity.getResources().getConfiguration()); config.densityDpi = 340; config.fontScale = 1;
                Context context = new ContextThemeWrapper(activity.createConfigurationContext(config), R.style.AppTheme);
                Prefs prefs = new Prefs(context); prefs.data.edit().putBoolean("panel_media", false).putBoolean("panel_blur", false).commit();
                for (int rotation = 0; rotation < 4; rotation++) for (boolean cutout : new boolean[]{false, true}) for (boolean status : new boolean[]{false, true}) for (boolean navigation : new boolean[]{false, true}) {
                    try { check(context, prefs, rotation, cutout, status, navigation); } catch (Exception failure) { throw new AssertionError(failure); }
                }
                for (int rotation = 0; rotation < 4; rotation++) try { checkManual(context, prefs, rotation); } catch (Exception failure) { throw new AssertionError(failure); }
                try { checkCurrentCutoutSource(context, prefs, activity.getDisplay()); } catch (Exception failure) { throw new AssertionError(failure); }
                try { checkWindowLocalMapping(); } catch (Exception failure) { throw new AssertionError(failure); }
                try { checkStatusDisabledTopCutout(context, prefs); } catch (Exception failure) { throw new AssertionError(failure); }
            });
            return "PASS: runtime-safe-area; " + assertions + " assertions; " + cases + " cases; raw renders in files/runtime-safe-area; no Samsung window-routing proof";
        } finally {
            test.runOnMainSync(() -> {
                SharedPreferences.Editor restore = data.edit();
                for (String key : FLAGS) if (before.containsKey(key)) restore.putBoolean(key, (Boolean) before.get(key)); else restore.remove(key);
                restore.commit(); activity.finish();
            });
        }
    }
    private void checkStatusDisabledTopCutout(Context context, Prefs prefs) throws Exception {
        prefs.data.edit().putBoolean("status_enabled", false).putBoolean("auto_placement", true).commit();
        int width = 748, height = 720, rotation = android.view.Surface.ROTATION_180;
        DockGeometry.Box cutout = new DockGeometry.Box(0, 0, 369, 66);
        Insets safe = Insets.of(0, 66, 0, 0);
        SafeAreaManager.Snapshot snapshot = new SafeAreaManager.Snapshot(1, "status-disabled-top-cutout", rotation,
            width, height, context.getResources().getDisplayMetrics().density, false, false, safe, safe, List.of(cutout));
        SafeAreaManager.Chrome chrome = SafeAreaManager.chrome(context, prefs, snapshot, Insets.NONE, Insets.NONE, Insets.NONE);
        CoverService owner = new CoverService(); owner.screenContext = context; owner.prefs = prefs; owner.placement = chrome.dock();
        Field area = CoverService.class.getDeclaredField("safeArea"); area.setAccessible(true); area.set(owner, snapshot);
        owner.resolveContentGeometry(new Point(width, height), rotation, List.of(cutout), chrome.anchor(), safe, chrome.homeInset());
        AppHubView.Listener listener = new AppHubView.Listener() {
            public void action(String id) { } public void editFavorites() { } public void editPinned() { }
            public void expand(boolean value) { } public void close() { }
        };
        AppHubView hub = new AppHubView(context, prefs, listener);
        FrameLayout host = owner.attachHubContent(hub); InterfaceCard card = (InterfaceCard) host.getChildAt(0);
        try {
            measure(host, width, height);
            View catalog = hub.findViewWithTag("hub-catalog");
            View grid = (View) field(hub, "grid");
            require(box(owner, "hubFrame").y() == 0, "with status disabled, App Hub background still starts at the physical top");
            View appContent = (View) field(hub, "appContent");
            require(appContent.getTop() >= 66 && catalog.getPaddingTop() == 0 && grid.getTop() >= 0,
                "180-degree App Hub content starts below the top cutout when status is disabled (contentTop="
                    + appContent.getTop() + ", catalogPadding=" + catalog.getPaddingTop() + ", gridTop=" + grid.getTop() + ")");
            require(appContent.getBottom() == height,
                "180-degree expanded App Hub body reaches the physical bottom without retaining the compact Dock reserve (top="
                    + appContent.getTop() + ", bottom=" + appContent.getBottom() + ", displayHeight=" + height + ")");
            require(grid.getBottom() == catalog.getHeight() - catalog.getPaddingBottom(),
                "180-degree app grid fills the catalog viewport through its bottom edge (gridBottom="
                    + grid.getBottom() + ", catalogHeight=" + catalog.getHeight() + ", bottomPadding=" + catalog.getPaddingBottom() + ")");
            require(chrome.dock().edge() == DockGeometry.TOP, "180-degree automatic shortcut bar remains at the top cutout edge");
            cases++;
        } finally { card.release(); host.removeAllViews(); }
    }
    private void checkCurrentCutoutSource(Context context, Prefs prefs, android.view.Display display) {
        Point size = SafeAreaManager.rawDisplaySize(display);
        // Keep each synthetic camera cutout on one edge only. Corner-touching
        // rectangles would also imply a second safe edge, contradicting the
        // single-edge physical insets supplied to DisplayCutout below.
        Rect[] bounds = {
            new Rect(size.x / 2 - 184, 0, size.x / 2 + 185, Math.min(66, size.y)),
            new Rect(Math.max(0, size.x - 66), size.y / 2 - 184, size.x, size.y / 2 + 185),
            new Rect(size.x / 2 - 184, Math.max(0, size.y - 66), size.x / 2 + 185, size.y),
            new Rect(0, size.y / 2 - 184, Math.min(66, size.x), size.y / 2 + 185)
        };
        Insets[] safe = {
            Insets.of(0, 66, 0, 0), Insets.of(0, 0, 66, 0),
            Insets.of(0, 0, 0, 66), Insets.of(66, 0, 0, 0)
        };
        for (int i = 0; i < bounds.length; i++) {
            DisplayCutout current = new DisplayCutout(new Rect(safe[i].left, safe[i].top, safe[i].right, safe[i].bottom), List.of(bounds[i]));
            SafeAreaManager.Snapshot snapshot = SafeAreaManager.resolve(context, prefs, display, size, safe[i], current, null);
            Rect actual = bounds[i];
            require(snapshot.cutouts().equals(List.of(new DockGeometry.Box(actual.left, actual.top, actual.width(), actual.height()))),
                "layout snapshot uses the active WindowInsets cutout bounds rather than re-reading stale Display geometry (case " + i + ")");
        }
        cases++;
    }
    private void checkManual(Context context, Prefs prefs, int rotation) throws Exception {
        require(!InterfaceCard.hideDuringGlassCapture(InterfaceCard.LAUNCHER)
                && InterfaceCard.hideDuringGlassCapture(InterfaceCard.TASKS)
                && InterfaceCard.hideDuringGlassCapture(InterfaceCard.CONTROLS),
            "launcher Dock remains visible while optional glass capture is pending; other pages retain their capture gate");
        int w = rotation % 2 == 0 ? 748 : 720, h = rotation % 2 == 0 ? 720 : 748;
        DockGeometry.Box cut = switch (rotation) { case 0 -> new DockGeometry.Box(379, 654, 369, 66); case 1 -> new DockGeometry.Box(654, 0, 66, 369); case 2 -> new DockGeometry.Box(0, 0, 369, 66); default -> new DockGeometry.Box(0, 379, 66, 369); };
        Insets manual = Insets.of(12, 28, 14, 20); prefs.data.edit().putBoolean("status_enabled", true).commit();
        var snapshot = new SafeAreaManager.Snapshot(1, "manual", rotation, w, h, 2.125f, true, false, Insets.of(0, 0, 0, 144), manual, List.of(cut));
        var chrome = SafeAreaManager.chrome(context, prefs, snapshot, Insets.of(0, 0, 0, 144), Insets.NONE, Insets.NONE);
        CoverService owner = new CoverService(); owner.screenContext = context; owner.prefs = prefs; owner.placement = chrome.dock();
        Field safety = CoverService.class.getDeclaredField("safeArea"); safety.setAccessible(true); safety.set(owner, snapshot);
        DockGeometry.Box widget = owner.resolveContentGeometry(new Point(w, h), rotation, List.of(cut), chrome.anchor(), manual, chrome.homeInset());
        var entry = (DockGeometry.Placement) field(owner, "panelEntryPlacement");
        var handle = SafeAreaManager.clockHandle(snapshot, owner.placement, entry, box(owner, "statusBox"), chrome.handleInsets());
        for (DockGeometry.Box part : List.of(owner.placement.touch(), handle.collapsed())) {
            inside(part, snapshot.rawFrame()); require(!SafeAreaGeometry.overlaps(part, snapshot.contentFrame()) && !SafeAreaGeometry.overlaps(part, cut), "Dock and collapsed handle stay outside the page and real camera");
        }
        DockGeometry.Box hubFrame = box(owner, "hubFrame");
        DockGeometry.Box controlStatus = box(owner, "controlStatusBox");
        require(hubFrame.x() == 0 && hubFrame.width() == w && hubFrame.bottom() == h
                && hubFrame.y() == controlStatus.bottom(),
            "expanded App Hub background spans the physical width and bottom, starting below the enabled status row (rotation="
                + rotation + ", hub=" + hubFrame + ", status=" + controlStatus + ")");
        for (DockGeometry.Box part : List.of(entry.touch(), owner.placement.panel(), controlStatus, box(owner, "taskFrame"), widget, handle.expanded())) {
            inside(part, snapshot.frame()); require(!SafeAreaGeometry.overlaps(part, cut), "manual UI stays clear of camera in all rotations");
        }
        for (String page : List.of("controls", "notifications")) {
            InterfaceCard card = owner.buildPanelCard(page, snapshot.rawFrame(), owner.placement.panel().y());
            try {
                measure(card, w, h); View content = card.getChildAt(0);
                inside(new DockGeometry.Box(content.getPaddingLeft(), content.getPaddingTop(), w - content.getPaddingLeft() - content.getPaddingRight(), h - content.getPaddingTop() - content.getPaddingBottom()), snapshot.frame());
                picture(card, "manual-" + page + "-" + rotation);
            } finally { card.release(); }
        }
        AppHubView.Listener listener = new AppHubView.Listener() { public void action(String id) { } public void editFavorites() { } public void editPinned() { } public void expand(boolean value) { } public void close() { } };
        for (boolean task : new boolean[]{false, true}) {
            AppHubView hub = new AppHubView(context, prefs, listener); hub.showTasks(task); FrameLayout host = owner.attachHubContent(hub); InterfaceCard card = (InterfaceCard) host.getChildAt(0);
            try {
                if (task) { var changed = CoverService.class.getDeclaredMethod("taskPageChanged", RecentTasksView.class); changed.setAccessible(true); changed.invoke(owner, hub.taskPage()); }
                measure(host, w, h);
                if (!task) {
                    View catalog = hub.findViewWithTag("hub-catalog");
                    View grid = (View) field(hub, "grid");
                    SafeAreaGeometry.Edges cutoutEdges = SafeAreaManager.cutoutEdges(snapshot.cutouts(), w, h);
                    View appContent = (View) field(hub, "appContent");
                    DockGeometry.Box available = box(owner, "hubAvailableFrame");
                    int expectedCatalogTop = 0; // Top exclusion is applied once by appDrawerGeometry.bodyTop().
                    int expectedBodyTop = Math.max(0, cutoutEdges.top() - available.y());
                    require(catalog.getPaddingLeft() == cutoutEdges.left() && catalog.getPaddingTop() == expectedCatalogTop
                            && catalog.getPaddingRight() == cutoutEdges.right() && catalog.getPaddingBottom() == cutoutEdges.bottom()
                            && appContent.getTop() >= expectedBodyTop,
                        "expanded app catalog reserves physical cutout edges without double-applying the top offset (rotation=" + rotation
                            + ", appContentTop=" + appContent.getTop() + ", expectedBodyTop=" + expectedBodyTop + ", available=" + available
                            + ", padding=" + catalog.getPaddingLeft() + "/" + catalog.getPaddingTop()
                            + "/" + catalog.getPaddingRight() + "/" + catalog.getPaddingBottom() + ", expected sides/bottom="
                            + cutoutEdges.left() + "/" + cutoutEdges.right() + "/" + cutoutEdges.bottom() + ")");
                    // appContent is positioned relative to the available host frame; its top-cutout
                    // clearance was already checked above using cutoutEdges.top() - available.y().
                    // Do not compare that local child offset to the full display-space cutout depth.
                    require(grid.getLeft() >= cutoutEdges.left() && grid.getTop() >= 0
                            && catalog.getWidth() - grid.getRight() >= cutoutEdges.right()
                            && catalog.getHeight() - grid.getBottom() >= cutoutEdges.bottom(),
                        "app icon drawing and hit-test view stay outside the cutout/shortcut strip (rotation=" + rotation + ", grid="
                            + grid.getLeft() + "," + grid.getTop() + ".." + grid.getRight() + "," + grid.getBottom() + ")");
                }
                View content = task ? hub.findViewWithTag("tasks-stage") : hub;
                Rect bounds = new Rect(); content.getDrawingRect(bounds); card.offsetDescendantRectToMyCoords(content, bounds);
                DockGeometry.Box measuredContent = new DockGeometry.Box(bounds.left, bounds.top, bounds.width(), bounds.height());
                // The expanded launcher owns a physical full-screen background;
                // only its task-page content is constrained by the configured safe area.
                inside(measuredContent, task ? snapshot.frame() : snapshot.rawFrame());
                picture(host, "manual-" + (task ? "tasks" : "launcher") + "-" + rotation);
            }
            finally { card.release(); host.removeAllViews(); }
        }
        // The compact entry must show the Dock itself, not an empty full-screen touch backdrop.
        AppHubView compact = new AppHubView(context, prefs, listener);
        compact.setExpanded(false);
        FrameLayout compactHost = owner.attachHubContent(compact);
        try {
            measure(compactHost, w, h);
            View dock = (View) field(compact, "dockHost");
            View dockRow = compact.findViewWithTag("hub-dock");
            require(dock.getVisibility() == View.VISIBLE
                    && dock.getMeasuredWidth() == w && dock.getMeasuredHeight() > 0
                    && dock.getBottom() <= compact.getHeight()
                    && dockRow != null && dockRow.getVisibility() == View.VISIBLE
                    && dockRow.getMeasuredWidth() > 0 && dockRow.getMeasuredHeight() > 0,
                "compact app entry renders a measured bottom Dock instead of only a full-screen swipe backdrop (rotation="
                    + rotation + ", hub=" + compact.getWidth() + "x" + compact.getHeight()
                    + ", dock=" + dock.getLeft() + "," + dock.getTop() + ".." + dock.getRight() + "," + dock.getBottom()
                    + ", row=" + (dockRow == null ? "missing" : dockRow.getWidth() + "x" + dockRow.getHeight()) + ")");
        } finally { compact.dispose(); compactHost.removeAllViews(); }
        var nativeFrame = SafeAreaManager.nativeFrame(w / 2.125f, h / 2.125f, new Point(w, h), 2.125f, widget, widget);
        require(nativeFrame.left() == 0 && nativeFrame.top() == 0 && Math.abs(nativeFrame.width() * 2.125f - widget.width()) < 1 && Math.abs(nativeFrame.height() * 2.125f - widget.height()) < 1, "native host already at safe bounds is not inset twice");
        cases++;
    }
    private void check(Context context, Prefs prefs, int rotation, boolean hasCutout, boolean showStatus, boolean showNavigation) throws Exception {
        int width = rotation % 2 == 0 ? 748 : 720, height = rotation % 2 == 0 ? 720 : 748;
        // Model a centered edge cutout, not a corner notch: the physical
        // safe inset fixture below intentionally describes exactly one edge.
        Rect cut = switch (rotation) {
            case 0 -> new Rect(190, 654, 559, 720);
            case 1 -> new Rect(654, 190, 720, 559);
            case 2 -> new Rect(190, 0, 559, 66);
            default -> new Rect(0, 190, 66, 559);
        };
        Insets physical = !hasCutout ? Insets.NONE : switch (rotation) { case 0 -> Insets.of(0, 0, 0, 66); case 1 -> Insets.of(0, 0, 66, 0); case 2 -> Insets.of(0, 66, 0, 0); default -> Insets.of(66, 0, 0, 0); };
        DisplayCutout displayCutout = hasCutout ? new DisplayCutout(new Rect(physical.left, physical.top, physical.right, physical.bottom), List.of(cut)) : null;
        Insets navigation = switch (rotation) { case 0 -> Insets.of(84, 0, 0, 0); case 1 -> Insets.of(0, 0, 0, 84); case 2 -> Insets.of(0, 0, 84, 0); default -> Insets.of(0, 84, 0, 0); };
        Insets mandatory = Insets.of(0, 0, 0, 12), status = Insets.of(0, 22, 0, 0);
        WindowInsets metrics = new WindowInsets.Builder().setDisplayCutout(displayCutout)
            .setInsets(WindowInsets.Type.statusBars(), status).setVisible(WindowInsets.Type.statusBars(), true)
            .setInsets(WindowInsets.Type.mandatorySystemGestures(), mandatory)
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), navigation)
            .setInsets(WindowInsets.Type.navigationBars(), showNavigation ? navigation : Insets.NONE).setVisible(WindowInsets.Type.navigationBars(), showNavigation).build();
        Insets expected = Insets.max(physical, Insets.max(status, showNavigation ? navigation : Insets.NONE));
        Insets actual = CoverService.contentInsets(metrics, displayCutout, width, height);
        require(expected.equals(actual), "current bars and mandatory edges only; hidden navigation must not reserve its old bounds (rotation=" + rotation + ", cutout=" + hasCutout + ", status=" + showStatus + ", navigation=" + showNavigation + ", expected=" + expected + ", actual=" + actual + ", statusInsets=" + metrics.getInsets(WindowInsets.Type.statusBars()) + ", navigationInsets=" + metrics.getInsets(WindowInsets.Type.navigationBars()) + ", navigationIgnoringVisibility=" + metrics.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()) + ", mandatory=" + metrics.getInsets(WindowInsets.Type.mandatorySystemGestures()) + ", physical=" + physical + ")");
        require(CoverService.contentInsets(null, displayCutout, width, height).equals(physical), "physical safe insets survive missing window metrics");
        DockGeometry.Box system = new DockGeometry.Box(actual.left, actual.top, width - actual.left - actual.right, height - actual.top - actual.bottom);
        List<DockGeometry.Box> cuts = hasCutout ? List.of(new DockGeometry.Box(cut.left, cut.top, cut.width(), cut.height())) : List.of();
        CoverService owner = new CoverService(); owner.screenContext = context; owner.prefs = prefs;
        prefs.data.edit().putBoolean("status_enabled", showStatus).commit();
        DockGeometry.Placement anchor = DockGeometry.resolve(width, height, cuts, 2.125f, (rotation + 3) % 4, .46f, .088f, hasCutout);
        owner.placement = DockGeometry.edgeTouch(anchor, width, height);
        // Exercise the same live safe-area path used by CoverService when it
        // mounts AppHubView, including the current-orientation cutout bounds.
        java.lang.reflect.Field safeAreaField = CoverService.class.getDeclaredField("safeArea");
        safeAreaField.setAccessible(true);
        safeAreaField.set(owner, new SafeAreaManager.Snapshot(-1, "", rotation, width, height, 2.125f,
            false, false, actual, actual, cuts));
        DockGeometry.Box widget = owner.resolveContentGeometry(new Point(width, height), rotation, cuts, anchor, actual, showNavigation ? navigation.bottom : 0);
        DockGeometry.Box panel = owner.placement.panel(), hub = box(owner, "hubFrame"), statusBox = box(owner, "controlStatusBox"), frame = box(owner, "panelFrame");
        DockGeometry.Box available = box(owner, "hubAvailableFrame"), taskArea = box(owner, "taskFrame");
        for (DockGeometry.Box area : List.of(panel, taskArea, widget, statusBox, box(owner, "cardSafeFrame"))) inside(area, system);
        require(available.equals(hub), "expanded app hub uses one dedicated viewport");
        require(hub.x() == 0 && hub.right() == width && hub.bottom() == height, "app hub spans the full width and reaches the physical screen bottom");
        require(hub.y() == (showStatus ? statusBox.bottom() : 0), "app hub top follows the visible status row only");
        if (rotation == android.view.Surface.ROTATION_180) {
            require(taskArea.y() >= system.y() && taskArea.bottom() <= system.bottom(), "task viewport remains within system-safe bounds");
            require(panel.y() >= system.y() && panel.bottom() <= system.bottom()
                    && panel.height() > 0,
                "rotated panel viewport stays inside the active system-safe area without assuming equal margins (rotation="
                    + rotation + ", panel=" + panel + ", system=" + system + ", cutout=" + cut
                    + ", status=" + showStatus + ", navigation=" + showNavigation + ")");
        }
        require(frame.equals(new DockGeometry.Box(0, 0, width, height)), "the backdrop viewport stays full screen");
        DockGeometry.Placement entry = (DockGeometry.Placement) field(owner, "panelEntryPlacement");
        if (entry.edge() == DockGeometry.TOP) {
            require(entry.visual().y() >= statusBox.bottom(), "entry artwork follows the status row below system top safety");
            require(entry.touch().y() == DockGeometry.panelContent(owner.placement, width, height, cuts).y(), "entry keeps its physical touch origin independently of content insets");
        }
        for (String page : List.of("controls", "notifications")) {
            InterfaceCard card = owner.buildPanelCard(page, frame, panel.y());
            try {
                measure(card, width, height); View content = card.getChildAt(0);
                inside(new DockGeometry.Box(content.getPaddingLeft(), content.getPaddingTop(), width - content.getPaddingLeft() - content.getPaddingRight(), height - content.getPaddingTop() - content.getPaddingBottom()), system);
                if (card.statusBar() != null) inside(new DockGeometry.Box(card.statusBar().getLeft(), card.statusBar().getTop(), card.statusBar().getWidth(), card.statusBar().getHeight()), system);
                RectF visual = new RectF(); card.visualBounds(visual); DockGeometry.Box pageBounds = box(owner, "cardSafeFrame");
                require(visual.equals(new RectF(pageBounds.x(), pageBounds.y(), pageBounds.right(), pageBounds.bottom())), "visible page follows safety while its host remains full screen");
                require(card.effectSafeArea().equals(pageBounds), "page effects do not follow the smaller content reservation");
                if (hasCutout && showStatus && showNavigation) {
                    picture(card, page + "-" + rotation);
                    if (rotation == android.view.Surface.ROTATION_180) {
                        int top = content.getPaddingTop(), bottom = content.getPaddingBottom();
                        int originalTop = entry.visual().y() + Ui.dp(context, 24);
                        DockGeometry.Box originalArea = new DockGeometry.Box(panel.x(), originalTop, panel.width(), system.bottom() - originalTop);
                        content.setPadding(content.getPaddingLeft(), originalTop + Ui.dp(context, 6), content.getPaddingRight(), height - system.bottom()); card.contentSafeBounds(originalArea);
                        measure(card, width, height); picture(card, page + "-" + rotation + "-before");
                        content.setPadding(content.getPaddingLeft(), top, content.getPaddingRight(), bottom); card.contentSafeBounds(panel); measure(card, width, height);
                    }
                }
                if (rotation == android.view.Surface.ROTATION_180 && page.equals("notifications")) {
                    NotificationCenterView center = card.findViewWithTag("notification-center"); View header = card.findViewWithTag("panel-header");
                    int headerTop = header.getTop(), viewportTop = content.getPaddingTop(), viewportBottom = content.getHeight() - content.getPaddingBottom();
                    java.util.ArrayList<android.service.notification.StatusBarNotification> messages = new java.util.ArrayList<>();
                    for (int i = 0; i < 12; i++) {
                        android.app.Notification notification = new android.app.Notification.Builder(context, "centering-fixture").setSmallIcon(R.drawable.ic_ms_notifications).setContentTitle("通知 " + i).setContentText("用于检查列表滚动时的稳定位置").build();
                        messages.add(new android.service.notification.StatusBarNotification(context.getPackageName(), context.getPackageName(), i, "centering", 10001, 0, 0, notification, android.os.Process.myUserHandle(), 0));
                    }
                    for (java.util.List<android.service.notification.StatusBarNotification> items : List.of(messages, java.util.List.<android.service.notification.StatusBarNotification>of())) {
                        center.update(true, items); measure(card, width, height);
                        require(header.getTop() == headerTop && content.getPaddingTop() == viewportTop && content.getHeight() - content.getPaddingBottom() == viewportBottom, "empty and long notification lists keep the same centered viewport");
                    }
                }
            } finally { card.release(); }
        }
        AppHubView.Listener listener = new AppHubView.Listener() { public void action(String id) { } public void editFavorites() { } public void editPinned() { } public void expand(boolean value) { } public void close() { } };
        AppHubView launcher = new AppHubView(context, prefs, listener);
        FrameLayout host = owner.attachHubContent(launcher); InterfaceCard card = (InterfaceCard) host.getChildAt(0);
        try {
            measure(host, width, height);
            require(new DockGeometry.Box(launcher.getLeft(), launcher.getTop(), launcher.getWidth(), launcher.getHeight()).equals(available), "launcher consumes the resolved safe bounds once");
            AppHubView original = new AppHubView(context, prefs, listener);
            try {
                measure(original, hub.width(), Math.min(hub.height(), available.height()));
                View body = (View) launcher.findViewWithTag("hub-catalog").getParent();
                View dock = launcher.getChildAt(launcher.getChildCount() - 1), oldDock = original.getChildAt(original.getChildCount() - 1);
                View oldBody = (View) original.findViewWithTag("hub-catalog").getParent();
                require(body.getWidth() == oldBody.getWidth(), "centering never changes horizontal geometry");
                int above = body.getTop() - launcher.getPaddingTop(), below = launcher.getHeight() - body.getPaddingBottom() - body.getBottom();
                SafeAreaGeometry.Edges cutoutEdges = SafeAreaManager.cutoutEdges(cuts, width, height);
                int expectedTopOffset = Math.max(0, cutoutEdges.top() - available.y());
                require(body.getHeight() == launcher.getHeight() - expectedTopOffset,
                    "expanded launcher body uses all available height after only the uncovered top cutout offset");
                require(Math.abs(above - expectedTopOffset) <= 1, "launcher body consumes only the top cutout depth not already covered by its host origin");
                require(Math.abs(below) <= 1, "expanded launcher body reaches the available frame bottom without a hidden-Dock reserve");
                View catalog = launcher.findViewWithTag("hub-catalog");
                View grid = (View) field(launcher, "grid");
                require(grid.getTop() == catalog.getPaddingTop()
                        && grid.getBottom() == catalog.getHeight() - catalog.getPaddingBottom(),
                    "expanded app grid fills the catalog viewport after applying each physical cutout edge once (rotation="
                        + rotation + ", status=" + showStatus + ", gridBottom=" + grid.getBottom()
                        + ", catalogHeight=" + catalog.getHeight() + ", bottomPadding=" + catalog.getPaddingBottom() + ")");
                // A newly-created launcher starts expanded, so its Dock is GONE and has
                // no measured top yet. Measure the reference Dock in its visible state.
                original.setExpanded(false); measure(original, hub.width(), Math.min(hub.height(), available.height()));
                int dockExpected = hub.bottom() - original.getHeight() + oldDock.getTop();
                launcher.setExpanded(false); measure(host, width, height);
                int dockCollapsed = launcher.getTop() + dock.getTop();
                require(dockCollapsed == dockExpected, "Dock returns to its original bottom anchor when collapsed");
                launcher.setExpanded(true); measure(host, width, height);
                int dockAfter = launcher.getTop() + dock.getTop();
                require(dockAfter == dockExpected, "Dock anchor survives collapse and expansion (rotation=" + rotation + ", cutout=" + hasCutout + ", status=" + showStatus + ", navigation=" + showNavigation + ", collapsed=" + dockCollapsed + ", actual=" + dockAfter + ", expected=" + dockExpected + ", launcherTop=" + launcher.getTop() + ", dockTop=" + dock.getTop() + ", oldDockTop=" + oldDock.getTop() + ", height=" + original.getHeight() + ")");
            } finally { original.dispose(); }
            if (hasCutout && showStatus && showNavigation) {
                picture(host, "launcher-" + rotation);
                if (rotation == android.view.Surface.ROTATION_180) {
                    launcher.centeringSpace(0); card.contentBounds(hub, frame); measure(host, width, height); picture(host, "launcher-" + rotation + "-before");
                    launcher.centeringSpace(hub.y() - available.y()); card.contentBounds(available, frame); measure(host, width, height);
                }
            }
        } finally { card.release(); host.removeAllViews(); }
        AppHubView tasks = new AppHubView(context, prefs, listener); tasks.showTasks(true);
        FrameLayout taskHost = owner.attachHubContent(tasks); InterfaceCard taskCard = (InterfaceCard) taskHost.getChildAt(0);
        try {
            java.lang.reflect.Method changed = CoverService.class.getDeclaredMethod("taskPageChanged", RecentTasksView.class); changed.setAccessible(true); changed.invoke(owner, tasks.taskPage());
            measure(taskHost, width, height);
            View stage = tasks.findViewWithTag("tasks-stage"); Rect bounds = new Rect(); stage.getDrawingRect(bounds); taskCard.offsetDescendantRectToMyCoords(stage, bounds);
            require(new DockGeometry.Box(bounds.left, bounds.top, bounds.width(), bounds.height()).equals(taskArea), "task stage consumes its centered safe frame without double insets");
            tasks.taskPage().data(List.of(new RecentTasks.Task(701, 2, 0, context.getPackageName() + "/.MainActivity", context.getPackageName(), false)), true, true, false, true, true, true, "图标模式");
            measure(taskHost, width, height);
            if (hasCutout && showStatus && showNavigation) {
                picture(taskHost, "tasks-" + rotation);
                if (rotation == android.view.Surface.ROTATION_180) {
                    tasks.taskPage().safeArea(hub, frame); taskCard.contentSafeBounds(hub); measure(taskHost, width, height); picture(taskHost, "tasks-" + rotation + "-before");
                    tasks.taskPage().safeArea(taskArea, frame); taskCard.contentSafeBounds(taskArea); measure(taskHost, width, height);
                }
            }
            for (int count : new int[]{0, 6}) {
                java.util.ArrayList<RecentTasks.Task> items = new java.util.ArrayList<>();
                for (int i = 0; i < count; i++) items.add(new RecentTasks.Task(701 + i, 2, 0, context.getPackageName() + "/.MainActivity", context.getPackageName(), false));
                tasks.taskPage().data(items, true, true, false, true, true, true, "图标模式"); measure(taskHost, width, height);
                Rect next = new Rect(); stage.getDrawingRect(next); taskCard.offsetDescendantRectToMyCoords(stage, next);
                require(next.equals(bounds), "empty and populated task lists keep the same centered viewport");
            }
        } finally { taskCard.release(); taskHost.removeAllViews(); }
        cases++;
    }

    /** Verify display-to-window conversion with offset compatibility bounds in every orientation. */
    private void checkWindowLocalMapping() {
        for (int rotation = 0; rotation < 4; rotation++) {
            int width = rotation % 2 == 0 ? 748 : 720;
            int height = rotation % 2 == 0 ? 720 : 748;
            Insets safe = switch (rotation) {
                case 0 -> Insets.of(0, 0, 0, 40);
                case 1 -> Insets.of(40, 0, 0, 0);
                case 2 -> Insets.of(0, 40, 0, 0);
                default -> Insets.of(0, 0, 40, 0);
            };
            SafeAreaManager.Snapshot area = new SafeAreaManager.Snapshot(1, "window-map-" + rotation,
                rotation, width, height, 2f, false, false, safe, safe, List.of());
            Rect maximum = new Rect(0, 0, width * 2, height * 2);
            Rect window = new Rect(24, 18, maximum.right - 24, maximum.bottom - 18);
            int localWidth = window.width(), localHeight = window.height();
            DockGeometry.Box mapped = SafeAreaManager.mapContent(area, area.contentFrame(), maximum, window, Insets.NONE);
            int left = Math.max(0, Math.min(localWidth, safe.left * 2 - window.left));
            int top = Math.max(0, Math.min(localHeight, safe.top * 2 - window.top));
            int right = Math.max(left, Math.min(localWidth, (width - safe.right) * 2 - window.left));
            int bottom = Math.max(top, Math.min(localHeight, (height - safe.bottom) * 2 - window.top));
            require(mapped.equals(new DockGeometry.Box(left, top, right - left, bottom - top)),
                "display safety maps once into offset window-local coordinates in every rotation (rotation="
                    + rotation + ", mapped=" + mapped + ", expected=" + new DockGeometry.Box(left, top, right - left, bottom - top) + ")");
            Insets ime = Insets.of(0, 0, 0, 16);
            DockGeometry.Box withIme = SafeAreaManager.mapContent(area, area.contentFrame(), maximum, window, ime);
            int imeBottom = Math.max(top, Math.min(bottom, localHeight - ime.bottom));
            require(withIme.equals(new DockGeometry.Box(left, top, right - left, imeBottom - top)),
                "IME inset is applied only in window-local coordinates without changing the display edge mapping (rotation="
                    + rotation + ", mapped=" + withIme + ")");
            cases++;
        }
    }
    private static Object field(Object owner, String name) throws Exception { Field field = owner.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(owner); }
    private static DockGeometry.Box box(CoverService owner, String name) throws Exception { return (DockGeometry.Box) field(owner, name); }
    private static void measure(View view, int width, int height) { view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)); view.layout(0, 0, width, height); }
    private void inside(DockGeometry.Box area, DockGeometry.Box safe) { require(area.width() > 0 && area.height() > 0 && area.x() >= safe.x() && area.y() >= safe.y() && area.right() <= safe.right() && area.bottom() <= safe.bottom(), "content " + area + " must stay inside " + safe); }
    private void require(boolean condition, String message) { assertions++; if (!condition) throw new AssertionError(message); }
    private void picture(View view, String name) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        try (FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) { view.draw(new Canvas(bitmap)); bitmap.compress(Bitmap.CompressFormat.PNG, 100, output); }
        finally { bitmap.recycle(); }
    }
}
