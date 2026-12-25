package io.github.flipcover.controls;

import android.app.KeyguardManager;
import android.app.ActivityOptions;
import android.app.TaskInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.hardware.HardwareBuffer;
import android.graphics.Bitmap;
import android.graphics.ColorSpace;
import android.os.Bundle;
import android.os.Process;
import android.view.Display;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Android 16 task API adapter. Executed only behind ShellService's owning-UID check. */
final class SystemRecentTasks {
    private final Context context;
    private final int userId;
    private final Object service;
    private final Class<?> contract;
    private boolean complete;
    SystemRecentTasks(Context context, int ownerUid) throws Exception {
        if (context == null || ownerUid < 0) throw new SecurityException("Missing application owner");
        this.context = context; userId = ownerUid / 100000;
        requirePermission("android.permission.REAL_GET_TASKS");
        service = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);
        contract = Class.forName("android.app.IActivityTaskManager");
    }
    private void requirePermission(String permission) {
        if (context.checkPermission(permission, Process.myPid(), Process.myUid()) != PackageManager.PERMISSION_GRANTED) throw new SecurityException("Shizuku lacks " + permission);
    }
    private boolean available(String permission, String method, Class<?>... parameters) {
        try { requirePermission(permission); contract.getMethod(method, parameters); return true; }
        catch (Exception error) { return false; }
    }
    private RecentTasks.Task requested(int display, JSONObject item) throws Exception {
        ComponentName component = ComponentName.unflattenFromString(item.getString("component"));
        int id = item.getInt("id");
        int sourceDisplay = item.getInt("displayId");
        if (component == null || id < 0 || item.getInt("userId") != userId || !RecentTasks.inPage(sourceDisplay, display)) throw new IllegalArgumentException("任务身份无效");
        return new RecentTasks.Task(id, sourceDisplay, userId, component.flattenToString(), component.getPackageName(), false);
    }
    private RecentTasks.Task requested(int display, String request) throws Exception {
        if (request == null || request.length() > 2048) throw new IllegalArgumentException("任务请求无效");
        return requested(display, new JSONObject(request));
    }
    private void checkDisplay(int id) {
        if (id <= 0) throw new IllegalArgumentException("A secondary display is required");
        Display display = context.getSystemService(DisplayManager.class).getDisplay(id);
        if (display == null || !display.isValid() || display.getState() != Display.STATE_ON || context.getSystemService(KeyguardManager.class).isKeyguardLocked()) throw new IllegalStateException("目标外屏已改变、息屏或锁定");
    }
    List<RecentTasks.Task> read(int display) throws Exception {
        return read(display, false);
    }
    List<RecentTasks.Task> read(int display, boolean page) throws Exception {
        checkDisplay(display);
        Object slice = contract.getMethod("getRecentTasks", int.class, int.class, int.class).invoke(service, RecentTasks.TASK_LIMIT, 0, userId);
        List<?> source = (List<?>) Class.forName("android.content.pm.ParceledListSlice").getMethod("getList").invoke(slice);
        complete = source.size() < RecentTasks.TASK_LIMIT;
        List<RecentTasks.Task> result = new ArrayList<>();
        for (Object object : source) {
            TaskInfo task = (TaskInfo) object;
            int taskDisplay = TaskInfo.class.getField("displayId").getInt(task), taskUser = TaskInfo.class.getField("userId").getInt(task);
            if (!(page ? RecentTasks.inPage(taskDisplay, display) : taskDisplay == display) || taskUser != userId || task.taskId < 0) continue;
            int type = (int) TaskInfo.class.getMethod("getActivityType").invoke(task);
            if (type != 0 && type != 1) continue; // Never expose launcher, recents or assistant tasks.
            ComponentName component = task.baseIntent == null ? null : task.baseIntent.getComponent();
            if (component == null) component = task.baseActivity;
            if (component == null || component.getPackageName().equals(context.getPackageName()) || component.getPackageName().equals("com.android.systemui")) continue;
            boolean visible = TaskInfo.class.getField("isVisible").getBoolean(task);
            result.add(new RecentTasks.Task(task.taskId, taskDisplay, taskUser, component.flattenToString(), component.getPackageName(), visible));
        }
        return result;
    }
    JSONObject execute(int display, String request, boolean clear) throws Exception {
        return execute(display, request, clear, false);
    }
    JSONObject execute(int display, String request, boolean clear, boolean explicit) throws Exception {
        return execute(display, request, clear, explicit, explicit);
    }
    JSONObject execute(int display, String request, boolean clear, boolean explicit, boolean page) throws Exception {
        List<RecentTasks.Task> before = read(display, page), targets = new ArrayList<>(), accepted = new ArrayList<>();
        int requestedCount = 0;
        if (clear) {
            requirePermission("android.permission.REMOVE_TASKS");
            if (request == null || request.length() > 65536) throw new IllegalArgumentException("清理请求过大");
            JSONArray items = new JSONArray(request);
            if (items.length() < 1 || items.length() > RecentTasks.TASK_LIMIT) throw new IllegalArgumentException("清理数量无效");
            requestedCount = items.length();
            Set<Integer> ids = new HashSet<>();
            for (int i = 0; i < items.length(); i++) {
                RecentTasks.Task expected = requested(display, items.getJSONObject(i));
                if (!explicit && expected.displayId() != display) throw new IllegalArgumentException("Dock 只能清理所选外屏任务");
                if (!ids.add(expected.id())) throw new IllegalArgumentException("重复任务");
                if (before.stream().anyMatch(task -> RecentTasks.canDismiss(expected, task, explicit))) targets.add(expected);
            }
            Method remove = contract.getMethod("removeTask", int.class);
            for (RecentTasks.Task expected : targets) {
                // Re-read just before every mutation: task IDs can be reused or moved to another display.
                List<RecentTasks.Task> current = read(display, page);
                if (current.stream().anyMatch(task -> RecentTasks.canDismiss(expected, task, explicit)) && Boolean.TRUE.equals(remove.invoke(service, expected.id()))) accepted.add(expected);
            }
        }
        List<RecentTasks.Task> after = clear ? read(display, page) : before;
        int removed = 0;
        for (RecentTasks.Task expected : accepted) if (after.stream().noneMatch(task -> RecentTasks.sameIdentity(expected, task))) removed++;
        JSONArray rows = new JSONArray(); for (RecentTasks.Task task : after) rows.put(json(task));
        return new JSONObject().put("tasks", rows).put("complete", complete).put("removed", removed).put("retained", requestedCount - removed)
            .put("canOpen", available("android.permission.START_TASKS_FROM_RECENTS", "startActivityFromRecents", int.class, Bundle.class))
            .put("canClear", available("android.permission.REMOVE_TASKS", "removeTask", int.class))
            .put("canSnapshot", available("android.permission.READ_FRAME_BUFFER", "takeTaskSnapshot", int.class, boolean.class)
                || available("android.permission.READ_FRAME_BUFFER", "getTaskSnapshot", int.class, boolean.class)
                || available("android.permission.READ_FRAME_BUFFER", "getTaskSnapshot", int.class, boolean.class, boolean.class));
    }
    JSONObject open(int display, String request) throws Exception {
        RecentTasks.Task expected = requested(display, request);
        requirePermission("android.permission.START_TASKS_FROM_RECENTS");
        Method start = contract.getMethod("startActivityFromRecents", int.class, Bundle.class);
        if (read(display, true).stream().noneMatch(task -> RecentTasks.sameTask(expected, task))) return new JSONObject().put("state", "gone");
        // An explicit card click restores the same task onto the selected secondary display.
        checkDisplay(display);
        int result = (int) start.invoke(service, expected.id(), ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());
        if (result < 0) throw new IllegalStateException("系统拒绝恢复任务：" + result);
        for (int attempt = 0; attempt < 6; attempt++) {
            if (read(display, true).stream().anyMatch(task -> RecentTasks.restored(expected, task, display))) return new JSONObject().put("state", "opened");
            if (attempt < 5) Thread.sleep(100); // Bounded verification on the Shizuku worker, never the UI thread.
        }
        return new JSONObject().put("state", "unconfirmed");
    }
    Bundle snapshot(int display, String request) throws Exception {
        RecentTasks.Task expected = requested(display, request);
        checkDisplay(display);
        if (expected.displayId() != display) { Bundle icon = new Bundle(); icon.putString("message", "点击切到外屏"); return icon; }
        requirePermission("android.permission.READ_FRAME_BUFFER");
        RecentTasks.Task current = read(display, true).stream().filter(task -> RecentTasks.sameTask(expected, task)).findFirst().orElseThrow(() -> new IllegalStateException("任务已改变"));
        Object snapshot = null;
        // One on-demand foreground snapshot. updateCache=true preserves the system's app-theme/secure rules.
        boolean canTake = available("android.permission.READ_FRAME_BUFFER", "takeTaskSnapshot", int.class, boolean.class);
        boolean canGet = available("android.permission.READ_FRAME_BUFFER", "getTaskSnapshot", int.class, boolean.class)
            || available("android.permission.READ_FRAME_BUFFER", "getTaskSnapshot", int.class, boolean.class, boolean.class);
        String acquisitionFailure = null;
        if (current.visible() && canTake) {
            try { snapshot = contract.getMethod("takeTaskSnapshot", int.class, boolean.class).invoke(service, expected.id(), true); }
            catch (Exception error) { acquisitionFailure = snapshotError(error); }
        }
        if (snapshot == null && canGet) {
            try { snapshot = cachedSnapshot(expected.id(), true); }
            catch (Exception error) { if (acquisitionFailure == null) acquisitionFailure = snapshotError(error); }
        }
        if (snapshot == null && canGet) {
            try { snapshot = cachedSnapshot(expected.id(), false); }
            catch (Exception error) { if (acquisitionFailure == null) acquisitionFailure = snapshotError(error); }
        }
        Bundle result = new Bundle(); result.putBoolean("retryable", snapshot == null);
        if (snapshot == null) {
            String reason = context.checkPermission("android.permission.READ_FRAME_BUFFER", Process.myPid(), Process.myUid()) != PackageManager.PERMISSION_GRANTED
                ? "缺少 READ_FRAME_BUFFER 权限"
                : !current.visible() && !canGet ? "任务不在前台且系统无缓存快照接口"
                : !canTake && !canGet ? "系统未提供任务快照接口"
                : acquisitionFailure != null ? "快照接口调用失败：" + acquisitionFailure
                : "系统未返回任务快照";
            result.putString("message", reason);
            return result;
        }
        result.putString("message", "快照已取得，正在读取画面");
        Class<?> type = Class.forName("android.window.TaskSnapshot");
        HardwareBuffer buffer = (HardwareBuffer) type.getMethod("getHardwareBuffer").invoke(snapshot);
        Bitmap wrapped = null, scaled = null, copy = null;
        try {
            ComponentName top = (ComponentName) type.getMethod("getTopActivityComponent").invoke(snapshot);
            if (!Boolean.TRUE.equals(type.getMethod("isRealSnapshot").invoke(snapshot))) { result.putString("message", "系统返回的是占位快照"); return result; }
            if (top == null || !expected.packageName().equals(top.getPackageName())) { result.putString("message", "快照所属任务与请求不一致"); return result; }
            if (buffer == null) { result.putString("message", "快照没有 HardwareBuffer"); return result; }
            if (buffer.getWidth() < 1 || buffer.getHeight() < 1 || (long) buffer.getWidth() * buffer.getHeight() > 8_000_000) { result.putString("message", "快照尺寸无效或超过安全上限"); return result; }
            wrapped = Bitmap.wrapHardwareBuffer(buffer, (ColorSpace) type.getMethod("getColorSpace").invoke(snapshot));
            if (wrapped == null) { result.putString("message", "HardwareBuffer 无法转换为 Bitmap"); return result; }
            float scale = Math.min(1f, 256f / Math.max(wrapped.getWidth(), wrapped.getHeight()));
            scaled = Bitmap.createScaledBitmap(wrapped, Math.max(1, Math.round(wrapped.getWidth() * scale)), Math.max(1, Math.round(wrapped.getHeight() * scale)), true);
            copy = scaled.copy(Bitmap.Config.ARGB_8888, false);
            // Revalidate after the potentially slow snapshot read. Secure/system theme snapshots stay placeholders.
            if (read(display, true).stream().noneMatch(task -> RecentTasks.sameTask(expected, task))) { result.putString("message", "读取快照期间任务已改变"); return result; }
            result.putParcelable("bitmap", copy); copy = null; result.putString("message", "快照画面读取成功");
            return result;
        } finally {
            if (copy != null) copy.recycle();
            if (scaled != null && scaled != wrapped) scaled.recycle();
            if (wrapped != null) wrapped.recycle();
            if (buffer != null) buffer.close();
        }
    }
    private static String snapshotError(Exception error) {
        Throwable cause = error instanceof java.lang.reflect.InvocationTargetException && error.getCause() != null ? error.getCause() : error;
        String detail = cause.getMessage();
        if (detail == null || detail.isBlank()) detail = "无详细信息";
        if (detail.length() > 100) detail = detail.substring(0, 100);
        return cause.getClass().getSimpleName() + " · " + detail;
    }
    private Object cachedSnapshot(int taskId, boolean lowResolution) throws Exception {
        Method method;
        try { method = contract.getMethod("getTaskSnapshot", int.class, boolean.class); }
        catch (NoSuchMethodException oldContract) { return contract.getMethod("getTaskSnapshot", int.class, boolean.class, boolean.class).invoke(service, taskId, lowResolution, false); }
        return method.invoke(service, taskId, lowResolution);
    }
    static JSONObject json(RecentTasks.Task task) throws org.json.JSONException {
        return new JSONObject().put("id", task.id()).put("displayId", task.displayId()).put("userId", task.userId()).put("component", task.component()).put("visible", task.visible());
    }
}
