package com.mascgaici.outerassistant;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Display;
import android.view.WindowManager;

public class AssistantService extends Service {
    public static volatile boolean isRunning = false;
    private static final String CHANNEL = "outer_assistant";
    private DisplayManager displayManager;
    private DisplayManager.DisplayListener displayListener;
    private NotchOverlay overlay;

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
        startForeground(41, buildNotification());
        displayManager = (DisplayManager)getSystemService(DISPLAY_SERVICE);
        displayListener = new DisplayManager.DisplayListener() {
            @Override public void onDisplayAdded(int id) { refresh(); }
            @Override public void onDisplayRemoved(int id) { refresh(); }
            @Override public void onDisplayChanged(int id) { refresh(); }
        };
        displayManager.registerDisplayListener(displayListener, null);
        isRunning = true;
        refresh();
    }

    private void refresh() {
        if (!Settings.canDrawOverlays(this)) return;
        Display target = chooseCoverDisplay();
        if (overlay != null) { overlay.detach(); overlay = null; }
        if (target == null) return;
        Context displayContext = createDisplayContext(target);
        if (Build.VERSION.SDK_INT >= 30) displayContext = displayContext.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        overlay = new NotchOverlay(displayContext, target.getDisplayId());
        overlay.attach();
    }

    private Display chooseCoverDisplay() {
        Display[] displays = displayManager.getDisplays();
        Display best = null;
        for (Display d : displays) {
            if (d.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
            android.util.DisplayMetrics m = new android.util.DisplayMetrics();
            d.getRealMetrics(m);
            int shortSide = Math.min(m.widthPixels, m.heightPixels);
            int longSide = Math.max(m.widthPixels, m.heightPixels);
            if (shortSide >= 600 && shortSide <= 900 && longSide <= 1100) {
                if (best == null || d.getDisplayId() < best.getDisplayId()) best = d;
            }
        }
        return best;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CHANNEL, "外屏助手运行状态", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
    }
    private Notification buildNotification() {
        if (Build.VERSION.SDK_INT >= 26) return new Notification.Builder(this, CHANNEL).setContentTitle("Z Flip5 外屏助手").setContentText("快捷栏正在运行").setSmallIcon(android.R.drawable.ic_menu_view).build();
        return new Notification.Builder(this).setContentTitle("Z Flip5 外屏助手").setSmallIcon(android.R.drawable.ic_menu_view).build();
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) { refresh(); return START_STICKY; }
    @Override public void onDestroy() {
        isRunning = false;
        if (displayManager != null && displayListener != null) displayManager.unregisterDisplayListener(displayListener);
        if (overlay != null) overlay.detach();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
