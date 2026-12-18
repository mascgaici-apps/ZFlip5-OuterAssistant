package com.mascgaici.outerassistant;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;

public class NotchOverlay {
    private final Context context;
    private final int displayId;
    private WindowManager wm;
    private NotchBarView bar;
    private WindowManager.LayoutParams params;
    private boolean attached;

    NotchOverlay(Context context, int displayId) { this.context = context; this.displayId = displayId; }

    void attach() {
        wm = (WindowManager)context.getSystemService(Context.WINDOW_SERVICE);
        bar = new NotchBarView(context);
        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        if (Build.VERSION.SDK_INT >= 30) params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        params.x = 0; params.y = 0;
        bar.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        bar.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                android.graphics.Rect r = NotchBarView.bestCutout(insets.getDisplayCutout().getBoundingRects());
                if (r != null) bar.placeAtCutout(r, context.getResources().getDisplayMetrics());
            }
            return v.onApplyWindowInsets(insets);
        });
        wm.addView(bar, params);
        attached = true;
        bar.requestApplyInsets();
    }
    void detach() {
        if (attached && wm != null && bar != null) {
            try { wm.removeView(bar); } catch (IllegalArgumentException ignored) { }
        }
        attached = false; bar = null;
    }
}
