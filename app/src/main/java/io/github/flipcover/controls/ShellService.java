package io.github.flipcover.controls;

import android.content.ComponentName;
import android.content.Context;
import android.os.Binder;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Runs only as a Shizuku UserService. No arbitrary command or shell string enters this boundary. */
public final class ShellService extends IShellService.Stub {
    private final int ownerUid;
    private final Context ownerContext;
    private final SystemControlCenter systemControlCenter = new SystemControlCenter();
    private long lastWifiScan;
    private SystemConnectivity connectivity;
    private SystemSwitches switches;
    private SystemAppPortrait portrait;
    private SystemSwitches switches() { if (switches == null) switches = new SystemSwitches(); return switches; }
    private SystemConnectivity connectivity() { if (connectivity == null) connectivity = new SystemConnectivity(ownerContext); return connectivity; }
    @Override public synchronized void watchConnectivity(IConnectivityListener listener) { checkCaller(); connectivity().watch(listener); }
    @Override public synchronized void watchSwitches(IConnectivityListener listener) { checkCaller(); switches().watch(listener); }
    public ShellService() { ownerUid = -1; ownerContext = null; }
    public ShellService(Context context) { ownerUid = context.getApplicationInfo().uid; ownerContext = context; }
    private void checkCaller() {
        if (ownerUid < 0 || Binder.getCallingUid() != ownerUid) throw new SecurityException("Caller is not the owning application");
    }
    @Override public synchronized String execute(String operation, int displayId, int value, String component) {
        checkCaller();
        try {
            return switch (operation) {
                case "rotation" -> rotation(displayId, value, false);
                case "rotation_auto" -> rotation(displayId, 0, true);
                case "rotation_read", "rotation_restore" -> calibrationRotation(displayId, operation.equals("rotation_restore"), component);
                case "brightness", "brightness_read" -> brightness(displayId, value, operation.equals("brightness"));
                case "cover_density_read" -> coverDensity(displayId, "read", 0, "");
                case "cover_density_set" -> coverDensity(displayId, "set", value, "");
                case "cover_density_restore" -> coverDensity(displayId, "restore", 0, component);
                case "cover_display_read" -> coverDisplayRead(displayId);
                case "cover_size_set" -> coverSize(displayId, component, false);
                case "cover_size_restore" -> coverSize(displayId, component, true);
                case "cover_mode_set" -> coverMode(displayId, component, false);
                case "cover_mode_restore" -> coverMode(displayId, component, true);
                case "states" -> states(displayId);
                case "system_controls" -> systemControls(value);
                case "location" -> location(displayId, value);
                case "app_display_read", "app_display_write" -> appDisplay(displayId, operation.equals("app_display_write"), component);
                case "app_portrait_open", "app_portrait_close" -> appPortrait(displayId, operation.equals("app_portrait_open"), component);
                case "wifi_details" -> wifiDetails(value);
                case "connectivity_states", "nfc_details", "hotspot_details", "nfc", "hotspot", "nfc_secure", "hotspot_config" -> connectivity().execute(operation, displayId, value, component);
                case "wifi", "bluetooth", "data", "airplane", "dnd" -> switchSetting(operation, displayId, value);
                case "tile_add", "tile_click" -> tile(operation, component);
                case "diagnostics" -> diagnostics(displayId);
                case "recent_tasks", "recent_page", "recent_clear", "recent_dismiss" -> recentTasks(displayId, component, operation.equals("recent_clear") || operation.equals("recent_dismiss"), operation.equals("recent_dismiss"), operation.equals("recent_page") || operation.equals("recent_dismiss"));
                case "recent_open" -> reply(true, "任务恢复结果", new SystemRecentTasks(ownerContext, ownerUid).open(displayId, component).toString());
                case "native_home" -> nativeHome(displayId);
                case "system_recents" -> systemRecents(displayId);
                default -> reply(false, "不支持的操作", "");
            };
        } catch (Exception e) {
            Throwable cause = e instanceof InvocationTargetException ? e.getCause() : e;
            return reply(false, "系统拒绝或接口不可用：" + cause.getClass().getSimpleName(), String.valueOf(cause.getMessage()));
        }
    }
    @Override public synchronized android.os.Bundle taskSnapshot(int displayId, String task) {
        checkCaller();
        try { return new SystemRecentTasks(ownerContext, ownerUid).snapshot(displayId, task); }
        catch (Exception error) {
            Throwable cause = error instanceof java.lang.reflect.InvocationTargetException && error.getCause() != null ? error.getCause() : error;
            String detail = cause.getMessage();
            if (detail == null || detail.isBlank()) detail = "无详细信息";
            if (detail.length() > 120) detail = detail.substring(0, 120);
            android.os.Bundle result = new android.os.Bundle();
            result.putString("message", "快照失败：" + cause.getClass().getSimpleName() + " · " + detail);
            result.putBoolean("retryable", false);
            return result;
        }
    }
    private String recentTasks(int display, String request, boolean clear, boolean explicit, boolean page) throws Exception {
        JSONObject result = new SystemRecentTasks(ownerContext, ownerUid).execute(display, request, clear, explicit, page);
        String message = clear ? "已从系统移除 " + result.getInt("removed") + " 个任务" + (result.getInt("retained") > 0 ? "，部分任务仍保留" : "") : "已同步外屏最近任务";
        return reply(true, message, result.toString());
    }
    private String rotation(int display, int rotation, boolean automatic) throws Exception {
        secondary(display);
        if (rotation < 0 || rotation > 3) throw new IllegalArgumentException("Invalid rotation");
        // Samsung keeps lock-screen orientation behind its own System setting.
        // Per-display user-rotation alone is insufficient while Keyguard is visible.
        Output allowLockScreen = run("settings", "put", "system", "lock_screen_allow_rotation", "1");
        Output verifyLockScreen = run("settings", "get", "system", "lock_screen_allow_rotation");
        if (!allowLockScreen.ok() || !CoverRotation.lockScreenRotationAllowed(verifyLockScreen.ok(), verifyLockScreen.text))
            return reply(false, "三星系统未允许锁屏旋转，外屏方向未更改", allowLockScreen.text + "\n" + verifyLockScreen.text);
        Output fixed = run("wm", "fixed-to-user-rotation", "-d", "" + display, automatic ? "default" : "enabled");
        if (!fixed.ok()) return reply(false, "外屏旋转策略设置失败", fixed.text);
        Output write = automatic ? run("cmd", "window", "user-rotation", "-d", "" + display, "free")
            : run("cmd", "window", "user-rotation", "-d", "" + display, "lock", "" + rotation);
        if (!write.ok()) return reply(false, "外屏方向设置失败，可尝试交回系统", write.text);
        Output read = run("cmd", "window", "user-rotation", "-d", "" + display);
        String expected = automatic ? "free" : "lock " + rotation;
        boolean verified = read.ok() && read.text.trim().equals(expected);
        return reply(verified, verified ? automatic ? "外屏旋转已交回系统" : "系统已确认锁定 " + (rotation * 90) + "°" : "已提交旋转，但无法确认结果", read.text);
    }
    private String calibrationRotation(int display, boolean restore, String request) throws Exception {
        secondary(display);
        if (restore) {
            JSONObject state = new JSONObject(request); String user = state.getString("user"), fixed = state.getString("fixed");
            if (!(user.equals("free") || user.matches("lock [0-3]")) || !java.util.Set.of("default", "enabled", "disabled").contains(fixed)) throw new IllegalArgumentException("Invalid rotation snapshot");
            Output mode = run("wm", "fixed-to-user-rotation", "-d", "" + display, fixed);
            if (!mode.ok()) return reply(false, "原旋转策略恢复失败", mode.text);
            Output write = user.equals("free") ? run("cmd", "window", "user-rotation", "-d", "" + display, "free") : run("cmd", "window", "user-rotation", "-d", "" + display, "lock", user.substring(5));
            if (!write.ok()) return reply(false, "原旋转方向恢复失败", write.text);
        }
        Output user = run("cmd", "window", "user-rotation", "-d", "" + display), fixed = run("wm", "fixed-to-user-rotation", "-d", "" + display);
        String u = user.text.trim(), f = fixed.text.trim();
        boolean valid = user.ok() && fixed.ok() && (u.equals("free") || u.matches("lock [0-3]")) && java.util.Set.of("default", "enabled", "disabled").contains(f);
        JSONObject result = new JSONObject().put("user", u).put("fixed", f);
        if (restore) { JSONObject expected = new JSONObject(request); valid &= u.equals(expected.getString("user")) && f.equals(expected.getString("fixed")); }
        return reply(valid, valid ? restore ? "已恢复校准前的旋转设置" : "已读取外屏旋转设置" : "无法确认外屏旋转设置", result.toString());
    }
    private String brightness(int display, int value, boolean write) throws Exception {
        activeSecondaryDisplay(display);
        Class<?> type = Class.forName("android.hardware.display.DisplayManagerGlobal");
        Object manager = type.getMethod("getInstance").invoke(null);
        if (write) {
            if (value < 5 || value > 100) throw new IllegalArgumentException("Brightness must be 5..100");
            java.lang.reflect.Method temporary = type.getMethod("setTemporaryBrightness", int.class, float.class);
            java.lang.reflect.Method persist = type.getMethod("setBrightness", int.class, float.class);
            // Match SystemUI's display-scoped slider: immediate brightness, then saved setting.
            temporary.invoke(manager, display, value / 100f);
            try { activeSecondaryDisplay(display); persist.invoke(manager, display, value / 100f); }
            catch (Exception error) {
                try { temporary.invoke(manager, display, Float.NaN); } catch (Exception ignored) { }
                throw error;
            }
        }
        java.lang.reflect.Method read = type.getMethod("getBrightness", int.class);
        activeSecondaryDisplay(display);
        float actual = (float) read.invoke(manager, display);
        // DPC applies updates asynchronously; this bounded confirmation is only for this request.
        for (int attempt = 0; write && attempt < 4 && (!Float.isFinite(actual) || Math.abs(actual - value / 100f) > .02f); attempt++) {
            android.os.SystemClock.sleep(60); activeSecondaryDisplay(display); actual = (float) read.invoke(manager, display);
        }
        if (!Float.isFinite(actual) || actual < 0 || actual > 1) return reply(false, "此显示器没有返回可用亮度", "");
        boolean confirmed = !write || Math.abs(actual - value / 100f) <= .02f;
        return reply(confirmed, !write ? "外屏亮度" : confirmed ? "已提交外屏亮度，系统设置返回 " + Math.round(actual * 100) + "%" : "请求 " + value + "% 后系统仍返回 " + Math.round(actual * 100) + "%，请检查系统自动亮度或显示限制", String.valueOf(actual));
    }
    private String nativeHome(int display) throws Exception {
        activeSecondaryDisplay(display);
        if (portrait != null) portrait.close();
        // Fixed component and owner user only; callers cannot supply an intent or shell command.
        Output result = run("am", "start", "-W", "--user", String.valueOf(ownerUid / 100000), "--display", String.valueOf(display), "-n", "com.android.systemui/.subscreen.SubHomeActivity", "-f", "0x10000000");
        activeSecondaryDisplay(display);
        boolean accepted = result.ok() && result.text.contains("Status: ok") && result.text.contains("Activity: com.android.systemui/.subscreen.SubHomeActivity");
        return reply(accepted, accepted ? "已返回三星原生卡片" : "三星未确认返回原生卡片，请重试", result.text);
    }
    private String systemRecents(int display) throws Exception {
        activeSecondaryDisplay(display);
        // Fixed Samsung component, selected display and owner user; never restart the launcher.
        String component = "com.sec.android.app.launcher/com.android.quickstep.RecentsActivity";
        Output result = run("am", "start", "-W", "--user", String.valueOf(ownerUid / 100000), "--display", String.valueOf(display), "-n", component);
        activeSecondaryDisplay(display);
        boolean accepted = result.ok() && result.text.contains("Status: ok") && result.text.contains("Activity: " + component);
        return reply(accepted, accepted ? "已请求在外屏打开系统最近任务" : "三星未接受最近任务请求，请重试或使用外屏多任务", result.text);
    }
    private void activeSecondaryDisplay(int id) {
        secondary(id);
        if (ownerContext == null) throw new IllegalStateException("外屏服务未就绪");
        android.view.Display target = ownerContext.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(id);
        if (target == null || !target.isValid() || target.getState() != android.view.Display.STATE_ON || ownerContext.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()) throw new IllegalStateException("目标外屏已改变、息屏或锁定");
    }
    private String appPortrait(int display, boolean open, String request) throws Exception {
        secondary(display);
        if (request == null || request.length() > 8192) throw new IllegalArgumentException("Invalid portrait request");
        if (open) {
            activeSecondaryDisplay(display);
            JSONObject read = new JSONObject(appDisplay(display, false, request));
            if (!read.optBoolean("ok") || !new JSONObject(read.getString("output")).optString("state").equals("ready")) return reply(false, "清晰竖屏暂不可用，请检查外屏授权和应用显示大小设置", "");
            if (portrait == null) portrait = new SystemAppPortrait(ownerContext, ownerUid);
            portrait.open(display, request);
        } else if (portrait != null) portrait.close(request);
        return reply(true, open ? "已提交清晰竖屏启动" : "已关闭清晰竖屏区域", "");
    }
    private String appDisplay(int display, boolean write, String request) throws Exception {
        secondary(display);
        return SystemAppDisplay.execute(ownerContext, ownerUid, display, write, request, new SystemAppDisplay.Settings() {
            public String read(String key) throws Exception {
                Output output = run(65536, "settings", "--user", String.valueOf(ownerUid / 100000), "get", "secure", key);
                if (!output.ok() || output.text.length() >= 60001) throw new IllegalStateException("Unable to read cover policy");
                String value = output.text.endsWith("\n") ? output.text.substring(0, output.text.length() - 1) : output.text;
                return value.equals("null") ? null : value;
            }
            public void write(String key, String value) throws Exception {
                if (!AppDisplayPolicy.KEY.equals(key)) throw new SecurityException("Not a cover size policy");
                Output output = value == null ? run("settings", "--user", String.valueOf(ownerUid / 100000), "delete", "secure", key) : run("settings", "--user", String.valueOf(ownerUid / 100000), "put", "secure", key, value);
                if (!output.ok()) throw new IllegalStateException("Unable to write cover policy");
            }
        });
    }
    private String states(int display) throws Exception {
        JSONObject values = new JSONObject();
        for (String id : SystemSwitches.IDS) values.put(id, switches().state(id));
        values.put("rotation_mode", -1);
        if (display > 0) { Output read = run("cmd", "window", "user-rotation", "-d", String.valueOf(display)); values.put("rotation_mode", CoverRotation.systemMode(read.ok(), read.text)); }
        values.put("system_controls", systemControlsState());
        values.put("nfc", connectivity().state("nfc")).put("hotspot", connectivity().state("hotspot"));
        return reply(true, "已读取系统状态", values.toString());
    }
    static int airplaneState() throws Exception {
        Output read = run("settings", "get", "global", "airplane_mode_on");
        return !read.ok() ? -1 : read.text.trim().equals("1") ? 1 : read.text.trim().equals("0") ? 0 : -1;
    }
    private int systemControlsState() throws Exception {
        Output read = run("dumpsys", "statusbar");
        return read.ok() ? SystemControlCenter.state(read.text) : -1;
    }
    private String systemControls(int value) throws Exception {
        if (value < -1 || value > 1) throw new IllegalArgumentException("Expected toggle, off or on");
        int before = systemControlsState();
        if (value == -1 && before < 0) return reply(false, "内外屏控制中心状态未知，请长按选择开启或关闭", "-1");
        boolean enabled = value == -1 ? before == 0 : value == 1;
        systemControlCenter.setEnabled(enabled);
        int after = systemControlsState();
        boolean confirmed = after == (enabled ? 1 : 0);
        String message = confirmed ? enabled ? "已开启内外屏控制中心" : "已关闭内外屏控制中心"
            : after < 0 ? "请求已提交，无法确认内外屏控制中心状态" : "已解除本工具限制，内外屏控制中心仍受其他系统限制";
        return reply(confirmed, message, String.valueOf(after));
    }
    private String wifiDetails(int refresh) throws Exception {
        if (refresh != 0 && refresh != 1) throw new IllegalArgumentException("Invalid scan request");
        String scanMessage = "扫描缓存";
        if (refresh == 1) {
            long now = android.os.SystemClock.elapsedRealtime();
            if (lastWifiScan != 0 && now - lastWifiScan < 30000) scanMessage = "刷新过于频繁，稍后再试";
            else { lastWifiScan = now; Output scan = run("cmd", "wifi", "start-scan"); scanMessage = scan.ok() ? "扫描已请求，再次刷新可读取更新" : "系统未接受扫描"; }
        }
        Output status = run("cmd", "wifi", "status"), saved = run("cmd", "wifi", "list-networks"), nearby = run("cmd", "wifi", "list-scan-results");
        JSONObject data = new JSONObject().put("status", status.ok() ? status.text : "").put("saved", saved.ok() ? saved.text : "").put("nearby", nearby.ok() ? nearby.text : "").put("scanMessage", scanMessage);
        return reply(status.ok() || saved.ok() || nearby.ok(), "Wi-Fi 读取完成", data.toString());
    }
    private String location(int display, int value) throws Exception {
        String user = String.valueOf(ownerUid / 100000);
        SystemLocation.Result result = SystemLocation.change(value, new SystemLocation.Access() {
            @Override public int read() throws Exception {
                activeSecondaryDisplay(display);
                Output output = run("cmd", "location", "is-location-enabled", "--user", user);
                return SystemLocation.state(output.ok(), output.text);
            }
            @Override public boolean write(boolean enabled) throws Exception {
                activeSecondaryDisplay(display);
                return run("cmd", "location", "set-location-enabled", String.valueOf(enabled), "--user", user).ok();
            }
        });
        return reply(result.ok(), result.message(), String.valueOf(result.state()));
    }
    private String switchSetting(String operation, int display, int value) throws Exception {
        int subscription = operation.equals("data") ? switches().dataSubscription() : -1;
        SystemSwitches.Result result = SystemSwitches.change(value, new SystemSwitches.Access() {
            @Override public boolean valid() {
                try { activeSecondaryDisplay(display); return !operation.equals("data") || subscription >= 0 && subscription == switches().dataSubscription(); }
                catch (Exception error) { return false; }
            }
            @Override public int read() throws Exception { return switches().state(operation, subscription); }
            @Override public boolean write(boolean enabled) throws Exception {
                if (operation.equals("data")) { switches().dataEnabled(subscription, enabled); return true; }
                String verb = enabled ? "enable" : "disable";
                return switch (operation) {
                    case "wifi" -> run("svc", "wifi", verb).ok();
                    case "bluetooth" -> run("cmd", "bluetooth_manager", verb).ok();
                    case "airplane" -> run("cmd", "connectivity", "airplane-mode", verb).ok();
                    case "dnd" -> run("cmd", "notification", "set_dnd", enabled ? "priority" : "all").ok();
                    default -> false;
                };
            }
        });
        return reply(result.ok(), result.message(), String.valueOf(result.state()));
    }
    private String tile(String operation, String encoded) throws Exception {
        ComponentName name = ComponentName.unflattenFromString(encoded);
        if (name == null || encoded.length() > 512) throw new IllegalArgumentException("Invalid tile component");
        Output help = run("cmd", "statusbar", "help");
        String command = operation.equals("tile_add") ? "add-tile" : "click-tile";
        if (!help.ok() || !help.text.contains(command)) return reply(false, "本机未提供此磁贴接口", help.text);
        if (operation.equals("tile_click")) {
            Output registered = run("settings", "get", "secure", "sysui_qs_tiles");
            if (!registered.ok() || !hasTile(registered.text, name)) return reply(false, "无法确认磁贴已在系统中注册，请先添加到系统快捷设置", registered.text);
        }
        Output output = run("cmd", "statusbar", command, name.flattenToString());
        return reply(output.ok(), output.ok() ? operation.equals("tile_add") ? "已提交系统磁贴注册，稍后可尝试点击" : "磁贴点击已发送；完成情况和状态由原应用决定" : "系统磁贴请求失败", output.text);
    }
    static boolean hasTile(String list, ComponentName wanted) {
        for (String entry : list.trim().split(",")) {
            String item = entry.trim();
            if (item.startsWith("custom(") && item.endsWith(")")) {
                ComponentName found = ComponentName.unflattenFromString(item.substring(7, item.length() - 1));
                if (wanted.equals(found)) return true;
            }
        }
        return false;
    }
    private String diagnostics(int display) throws Exception {
        StringBuilder report = new StringBuilder("Shizuku UserService uid=").append(android.os.Process.myUid()).append('\n');
        if (display > 0) {
            report.append("外屏尺寸：\n").append(run("wm", "size", "-d", "" + display).text);
            report.append("外屏密度：\n").append(run("wm", "density", "-d", "" + display).text);
            report.append("外屏旋转：\n").append(run("cmd", "window", "user-rotation", "-d", "" + display).text);
        }
        Output help = run("cmd", "statusbar", "help");
        report.append("系统磁贴 add-tile：").append(help.text.contains("add-tile")).append('\n');
        report.append("系统磁贴 click-tile：").append(help.text.contains("click-tile")).append('\n');
        Output power = run(262144, "dumpsys", "power");
        if (power.ok()) report.append(PowerDiagnostics.system(power.text));
        else report.append("电源服务省电状态：读取失败（退出码 ").append(power.code).append("）\n");
        return reply(true, "只读检测完成", report.toString());
    }
    private void validateCoverDisplay(int display) throws Exception {
        if (!"samsung".equalsIgnoreCase(android.os.Build.MANUFACTURER)
                || android.os.Build.MODEL == null
                || !android.os.Build.MODEL.toUpperCase(java.util.Locale.ROOT).startsWith("SM-F731")
                || display != 1) throw new SecurityException("仅允许在 SM-F731 系列的外屏 Display 1 操作");
        android.view.Display target = ownerContext.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(display);
        if (target == null || !target.isValid()) throw new IllegalStateException("外屏 Display 1 不可用");
    }
    private android.view.Display coverDisplay(int display) throws Exception {
        validateCoverDisplay(display);
        return ownerContext.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(display);
    }
    private String coverDisplayRead(int display) throws Exception {
        android.view.Display target = coverDisplay(display);
        Output size = run("wm", "size", "-d", String.valueOf(display));
        String physical = physicalSize(target, size.text);
        StringBuilder out = new StringBuilder("Physical size: ").append(physical);
        java.util.regex.Matcher override = java.util.regex.Pattern.compile("Override size:\\s*(\\d+x\\d+)").matcher(size.text == null ? "" : size.text);
        if (override.find()) out.append("\nOverride size: ").append(override.group(1));
        out.append("\nActive mode: ").append(modeSummary(target.getMode())).append("Hz");
        out.append("\nSupported modes:");
        android.view.Display.Mode[] supported = target.getSupportedModes();
        if (supported != null) {
            for (android.view.Display.Mode mode : supported) {
                String summary = modeSummary(mode);
                if (!summary.isEmpty()) out.append("\n").append(summary).append("Hz");
            }
        }
        if (supported == null || supported.length == 0) {
            String active = modeSummary(target.getMode());
            if (!active.isEmpty()) out.append("\n").append(active).append("Hz");
            out.append("\nMode diagnostic: Display API returned no supported modes; showing active mode only");
        }
        Output preferred = run("cmd", "display", "get-user-preferred-display-mode", String.valueOf(display));
        out.append("\nPreferred mode: ").append(preferred.ok() ? normalizePreferredMode(preferred.text) : "unavailable (" + preferred.text.trim() + ")");
        if (!size.ok()) out.append("\nwm size diagnostic: ").append(size.text.trim());
        return reply(true, "已读取外屏分辨率与显示模式", out.toString());
    }
    private static String physicalSize(android.view.Display target, String wmOutput) {
        java.util.regex.Matcher parsed = java.util.regex.Pattern.compile("Physical size:\\s*(\\d+)x(\\d+)").matcher(wmOutput == null ? "" : wmOutput);
        if (parsed.find()) return parsed.group(1) + "x" + parsed.group(2);
        android.view.Display.Mode best = null;
        for (android.view.Display.Mode mode : target.getSupportedModes()) {
            if (best == null || (long) SafeAreaManager.modePhysicalWidth(mode) * SafeAreaManager.modePhysicalHeight(mode) > (long) SafeAreaManager.modePhysicalWidth(best) * SafeAreaManager.modePhysicalHeight(best)) best = mode;
        }
        if (best == null) best = target.getMode();
        return best == null ? "" : SafeAreaManager.modePhysicalWidth(best) + "x" + SafeAreaManager.modePhysicalHeight(best);
    }
    private static String modeSummary(android.view.Display.Mode mode) {
        if (mode == null) return "";
        // Display.Mode stores refresh rate as float; round binary float noise
        // without losing meaningful fractional rates such as 59.94 Hz.
        String fps = java.math.BigDecimal.valueOf(mode.getRefreshRate())
                .setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        return SafeAreaManager.modePhysicalWidth(mode) + "x" + SafeAreaManager.modePhysicalHeight(mode) + "@" + fps;
    }
    private static String normalizePreferredMode(String text) {
        if (text == null || text.toLowerCase(java.util.Locale.ROOT).contains("null")) return "null";
        java.util.regex.Matcher width = java.util.regex.Pattern.compile("width\\s*[=:]\\s*(\\d+)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
        java.util.regex.Matcher height = java.util.regex.Pattern.compile("height\\s*[=:]\\s*(\\d+)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
        java.util.regex.Matcher rate = java.util.regex.Pattern.compile("(?:fps|refreshRate|refresh\\s*rate)\\s*[=:]\\s*([0-9]+(?:\\.[0-9]+)?)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
        if (width.find() && height.find() && rate.find()) {
            String fps = new java.math.BigDecimal(rate.group(1)).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
            return width.group(1) + "x" + height.group(1) + "@" + fps;
        }
        java.util.regex.Matcher tuple = java.util.regex.Pattern.compile("(?:User preferred display mode:\\s*)?(\\d{3,4})\\s*x\\s*(\\d{3,4})\\s*@\\s*([0-9]+(?:\\.[0-9]+)?)\\s*(?:fps|Hz)?", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
        if (tuple.find()) {
            String fps = new java.math.BigDecimal(tuple.group(3)).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
            return tuple.group(1) + "x" + tuple.group(2) + "@" + fps;
        }
        java.util.regex.Matcher spaced = java.util.regex.Pattern.compile("(?:User preferred display mode:\\s*)?(\\d{3,4})\\s+(\\d{3,4})\\s+([0-9]+(?:\\.[0-9]+)?)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
        if (spaced.find()) {
            String fps = new java.math.BigDecimal(spaced.group(3)).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
            return spaced.group(1) + "x" + spaced.group(2) + "@" + fps;
        }
        java.util.regex.Matcher compact = java.util.regex.Pattern.compile("(\\d{3,4})x(\\d{3,4})@([0-9]+(?:\\.[0-9]+)?)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
        if (compact.find()) {
            String fps = new java.math.BigDecimal(compact.group(3)).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
            return compact.group(1) + "x" + compact.group(2) + "@" + fps;
        }
        return text.trim().replaceAll("\\s+", " ");
    }
    private String coverSize(int display, String request, boolean restore) throws Exception {
        android.view.Display target = coverDisplay(display);
        Output before = run("wm", "size", "-d", String.valueOf(display));
        if (!before.ok() && (target.getSupportedModes() == null || target.getSupportedModes().length == 0))
            return reply(false, "读取外屏物理分辨率失败，Display API 也未提供可用模式", before.text);
        String physical = physicalSize(target, before.text);
        if (physical.isEmpty()) return reply(false, "系统没有报告外屏物理尺寸，且 Display API 未提供可用模式", before.text);
        // Logical dimensions may be larger or use a different aspect ratio than the panel.
        // This changes compositor scaling only; it cannot create additional physical pixels.
        String command;
        String expected;
        if (restore) {
            if ("reset".equals(request)) { command = "reset"; expected = ""; }
            else if (request != null && request.matches("override:[0-9]{3,4}x[0-9]{3,4}")) {
                expected = request.substring("override:".length()); command = expected;
            } else throw new IllegalArgumentException("分辨率恢复点无效");
        } else {
            if (request == null || !request.matches("[0-9]{3,4}x[0-9]{3,4}")) throw new IllegalArgumentException("分辨率格式应为 宽x高");
            expected = request;
            String[] parts = request.split("x"); int width = Integer.parseInt(parts[0]), height = Integer.parseInt(parts[1]);
            if (width < 320 || height < 320 || width > 4096 || height > 4096) throw new IllegalArgumentException("逻辑分辨率宽、高均须在 320–4096 之间");
            command = request;
        }
        Output write = run("wm", "size", command, "-d", String.valueOf(display));
        if (!write.ok()) return reply(false, restore ? "恢复外屏分辨率失败" : "系统拒绝修改外屏分辨率", before.text + "\n" + write.text);
        Output after = run("wm", "size", "-d", String.valueOf(display));
        if (!after.ok()) return reply(false, "命令已提交，但无法重新读取分辨率", after.text);
        java.util.regex.Matcher override = java.util.regex.Pattern.compile("Override size:\\s*(\\d+x\\d+)").matcher(after.text);
        boolean verified = restore ? expected.isEmpty() ? !override.find() : override.find() && expected.equals(override.group(1))
                : override.find() && expected.equals(override.group(1));
        return reply(verified, verified ? restore ? "外屏原始分辨率状态已恢复并确认" : "外屏逻辑分辨率已修改并确认" : "系统命令已执行，但分辨率校验未通过", before.text + "\n操作结果：\n" + write.text + "\n修改后：\n" + after.text);
    }
    private String coverMode(int display, String request, boolean restore) throws Exception {
        android.view.Display target = coverDisplay(display);
        String selected = request;
        if (restore && "reset".equals(request)) {
            Output clear = run("cmd", "display", "clear-user-preferred-display-mode", String.valueOf(display));
            if (!clear.ok()) return reply(false, "恢复系统自动刷新率失败；设备可能不支持按屏幕清除显示模式", clear.text);
            Output verify = run("cmd", "display", "get-user-preferred-display-mode", String.valueOf(display));
            boolean ok = verify.ok() && normalizePreferredMode(verify.text).equals("null");
            return reply(ok, ok ? "已清除外屏强制显示模式，交回系统管理" : "已提交恢复，但无法确认系统已清除偏好模式", clear.text + "\n" + verify.text);
        }
        if (restore && request != null && request.matches("[0-9]{3,4}x[0-9]{3,4}@[0-9]+(?:\\.[0-9]+)?")) selected = request;
        if (!restore && (request == null || !request.matches("[0-9]{3,4}x[0-9]{3,4}@[0-9]+(?:\\.[0-9]+)?"))) throw new IllegalArgumentException("显示模式格式应为 宽x高@刷新率");
        java.util.regex.Matcher parsed = java.util.regex.Pattern.compile("(\\d+)x(\\d+)@([0-9]+(?:\\.[0-9]+)?)").matcher(selected == null ? "" : selected);
        if (!parsed.matches()) throw new IllegalArgumentException("显示模式恢复点无效");
        int width = Integer.parseInt(parsed.group(1)), height = Integer.parseInt(parsed.group(2));
        float fps = Float.parseFloat(parsed.group(3));
        android.view.Display.Mode supported = null;
        for (android.view.Display.Mode mode : target.getSupportedModes()) {
            if (SafeAreaManager.modePhysicalWidth(mode) == width && SafeAreaManager.modePhysicalHeight(mode) == height && Math.abs(mode.getRefreshRate() - fps) < 0.01f) { supported = mode; break; }
        }
        if (supported == null) throw new IllegalArgumentException("外屏不支持 " + selected + "；只能选择系统报告的支持模式");
        Output write = run("cmd", "display", "set-user-preferred-display-mode", String.valueOf(width), String.valueOf(height), Float.toString(fps), String.valueOf(display));
        if (!write.ok()) return reply(false, "系统拒绝设置外屏刷新率／显示模式", write.text);
        Output verify = run("cmd", "display", "get-user-preferred-display-mode", String.valueOf(display));
        String normalized = verify.ok() ? normalizePreferredMode(verify.text) : "unavailable";
        boolean preferredMatches = false;
        java.util.regex.Matcher actual = java.util.regex.Pattern.compile("(\\d{3,4})x(\\d{3,4})@([0-9]+(?:\\.[0-9]+)?)").matcher(normalized);
        if (actual.matches()) {
            preferredMatches = Integer.parseInt(actual.group(1)) == width
                    && Integer.parseInt(actual.group(2)) == height
                    && Math.abs(Float.parseFloat(actual.group(3)) - fps) < 0.01f;
        }
        boolean ok = verify.ok() && preferredMatches;
        return reply(ok, ok ? "外屏显示模式偏好已设置并确认；实际生效帧率仍以系统活动模式为准" : "命令已提交，但系统未确认所请求的显示模式", write.text + "\n偏好模式： " + verify.text + "\n规范化结果：" + normalized + "\n当前活动模式：" + modeSummary(target.getMode()) + "Hz");
    }
    private String coverDensity(int display, String action, int density, String restore) throws Exception {
        if (!"samsung".equalsIgnoreCase(android.os.Build.MANUFACTURER)
                || android.os.Build.MODEL == null
                || !android.os.Build.MODEL.toUpperCase(java.util.Locale.ROOT).startsWith("SM-F731")
                || display != 1) throw new SecurityException("仅允许在 SM-F731 系列的外屏 Display 1 操作");
        android.view.Display target = ownerContext.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(display);
        if (target == null || !target.isValid()) throw new IllegalStateException("外屏 Display 1 不可用");
        if (action.equals("set") && (density < 72 || density > 600)) throw new IllegalArgumentException("DPI 必须在 72–600 之间");
        if (action.equals("restore") && !(restore.equals("reset") || restore.matches("override:[0-9]{2,4}"))) throw new IllegalArgumentException("恢复点无效");
        Output before = run("wm", "density", "-d", String.valueOf(display));
        if (!before.ok() || !before.text.contains("Physical density:")) return reply(false, "读取外屏 DPI 失败", before.text);
        if (action.equals("read")) return reply(true, "已读取外屏系统 DPI", before.text);
        Output write;
        if (action.equals("set")) write = run("wm", "density", String.valueOf(density), "-d", String.valueOf(display));
        else if (restore.equals("reset")) write = run("wm", "density", "reset", "-d", String.valueOf(display));
        else write = run("wm", "density", restore.substring("override:".length()), "-d", String.valueOf(display));
        if (!write.ok()) return reply(false, action.equals("set") ? "系统拒绝修改外屏 DPI" : "恢复外屏 DPI 失败", write.text);
        Output after = run("wm", "density", "-d", String.valueOf(display));
        if (!after.ok() || !after.text.contains("Physical density:")) return reply(false, "命令已提交，但无法重新读取确认", write.text + "\n" + after.text);
        java.util.regex.Matcher expected = java.util.regex.Pattern.compile("Override density: ([0-9]+)").matcher(after.text);
        boolean verified = action.equals("set") ? expected.find() && Integer.parseInt(expected.group(1)) == density
                : restore.equals("reset") ? !expected.find() : expected.find() && Integer.parseInt(expected.group(1)) == Integer.parseInt(restore.substring("override:".length()));
        return reply(verified, verified ? action.equals("set") ? "外屏系统 DPI 已修改并确认" : "外屏原始 DPI 状态已恢复并确认" : "系统命令已执行，但 DPI 校验未通过", before.text + "\n操作结果：\n" + write.text + "\n修改后：\n" + after.text);
    }
    private static void secondary(int id) { if (id <= 0) throw new IllegalArgumentException("A secondary display is required"); }
    private record Output(int code, String text) { boolean ok() { return code == 0 && !text.contains("Exception") && !text.contains("Error:"); } }
    private static Output run(String... arguments) throws Exception { return run(16384, arguments); }
    private static Output run(int limit, String... arguments) throws Exception {
        Process process = new ProcessBuilder(arguments).redirectErrorStream(true).start();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Thread reader = new Thread(() -> {
            try (InputStream stream = process.getInputStream()) {
                byte[] buffer = new byte[1024]; int count;
                while ((count = stream.read(buffer)) != -1) {
                    synchronized (bytes) { if (bytes.size() < limit) bytes.write(buffer, 0, Math.min(count, limit - bytes.size())); }
                }
            } catch (Exception ignored) { }
        }, "shell-output");
        reader.setDaemon(true); reader.start();
        try {
            if (!process.waitFor(4, TimeUnit.SECONDS)) { process.destroyForcibly(); return new Output(-1, "操作超时"); }
            reader.join(500);
            synchronized (bytes) { return new Output(process.exitValue(), new String(bytes.toByteArray(), StandardCharsets.UTF_8)); }
        } finally {
            process.destroy();
            try { process.getInputStream().close(); process.getOutputStream().close(); } catch (Exception ignored) { }
        }
    }
    private static String reply(boolean ok, String message, String output) {
        try { return new JSONObject().put("ok", ok).put("message", message).put("output", output).toString(); }
        catch (Exception e) { return "{\"ok\":false,\"message\":\"结果编码失败\"}"; }
    }
    @Override public void destroy() {
        int caller = Binder.getCallingUid();
        if (caller == ownerUid || caller == 0 || caller == 2000) { if (portrait != null) portrait.close(); System.exit(0); }
    }
}
