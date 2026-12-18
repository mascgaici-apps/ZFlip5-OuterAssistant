package com.mascgaici.outerassistant;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

public class MainActivity extends Activity {
    private Switch assistantSwitch;
    private boolean updating;
    private static final int REQUEST_OVERLAY = 701;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(8, 25, 48));
        getWindow().setNavigationBarColor(Color.rgb(8, 25, 48));
        getWindow().getDecorView().setSystemUiVisibility(0);
        buildUi();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28), dp(32), dp(28), dp(32));
        root.setBackgroundColor(Color.rgb(8, 25, 48));

        TextView title = new TextView(this);
        title.setText("Z Flip5 外屏助手");
        title.setTextColor(Color.WHITE);
        title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitle = new TextView(this);
        subtitle.setText("在外屏缺口位置显示快捷栏");
        subtitle.setTextColor(Color.rgb(151, 184, 220));
        subtitle.setTextSize(14);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(10); sp.bottomMargin = dp(42);
        root.addView(subtitle, sp);

        assistantSwitch = new Switch(this);
        assistantSwitch.setText("启动外屏助手");
        assistantSwitch.setTextColor(Color.WHITE);
        assistantSwitch.setTextSize(18);
        assistantSwitch.setPadding(dp(4), dp(18), dp(4), dp(18));
        assistantSwitch.setChecked(AssistantService.isRunning);
        assistantSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (updating) return;
            if (checked) enableAssistant(); else stopAssistant();
        });
        root.addView(assistantSwitch, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(this);
        hint.setText("黑色胶囊 · 白色线条图标 · 自动跟随外屏缺口");
        hint.setTextColor(Color.rgb(125, 158, 196));
        hint.setTextSize(12);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(24);
        root.addView(hint, hp);
        setContentView(root);
    }

    private void enableAssistant() {
        if (!Settings.canDrawOverlays(this)) {
            updating = true; assistantSwitch.setChecked(false); updating = false;
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivityForResult(i, REQUEST_OVERLAY);
            return;
        }
        Intent service = new Intent(this, AssistantService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
    }

    private void stopAssistant() { stopService(new Intent(this, AssistantService.class)); }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == REQUEST_OVERLAY && Settings.canDrawOverlays(this)) {
            updating = true; assistantSwitch.setChecked(true); updating = false;
            enableAssistant();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (assistantSwitch != null && assistantSwitch.isChecked() != AssistantService.isRunning) {
            updating = true; assistantSwitch.setChecked(AssistantService.isRunning); updating = false;
        }
    }
    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }
}
