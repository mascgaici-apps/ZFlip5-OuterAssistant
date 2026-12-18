package com.mascgaici.outerassistant;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.accessibility.AccessibilityManager;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;

public class MainActivity extends Activity {
    private Switch assistantSwitch;
    private boolean changing;
    private AssistantPrefs prefs;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new AssistantPrefs(this);
        getWindow().setStatusBarColor(Color.rgb(7, 24, 47));
        getWindow().setNavigationBarColor(Color.rgb(7, 24, 47));
        buildUi();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28), dp(32), dp(28), dp(32));
        root.setBackgroundColor(Color.rgb(7, 24, 47));

        TextView title = new TextView(this);
        title.setText("Z Flip5 外屏助手");
        title.setTextColor(Color.WHITE);
        title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitle = new TextView(this);
        subtitle.setText("自动识别外屏缺口 · 快捷栏跟随屏幕旋转");
        subtitle.setTextColor(Color.rgb(157, 190, 226));
        subtitle.setTextSize(13);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sub = new LinearLayout.LayoutParams(-1, -2);
        sub.topMargin = dp(12); sub.bottomMargin = dp(48);
        root.addView(subtitle, sub);

        assistantSwitch = new Switch(this);
        assistantSwitch.setText("开启外屏助手");
        assistantSwitch.setTextColor(Color.WHITE);
        assistantSwitch.setTextSize(18);
        assistantSwitch.setPadding(dp(4), dp(18), dp(4), dp(18));
        assistantSwitch.setChecked(prefs.enabled());
        assistantSwitch.setOnCheckedChangeListener(this::onToggle);
        root.addView(assistantSwitch, new LinearLayout.LayoutParams(-1, -2));

        TextView foot = new TextView(this);
        foot.setText("黑色快捷栏 · 白色线条图标 · 无边框");
        foot.setTextColor(Color.rgb(121, 153, 190));
        foot.setTextSize(12);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.topMargin = dp(28);
        root.addView(foot, fp);
        setContentView(root);
    }

    private void onToggle(CompoundButton button, boolean checked) {
        if (changing) return;
        if (!checked) { prefs.setEnabled(false); AssistantService.requestRefresh(this); return; }
        if (isAccessibilityEnabled()) { prefs.setEnabled(true); prefs.setPendingEnable(false); AssistantService.requestRefresh(this); return; }

        changing = true; assistantSwitch.setChecked(false); changing = false;
        new AlertDialog.Builder(this)
            .setTitle("需要开启无障碍服务")
            .setMessage("外屏助手需要无障碍服务，才能在外屏显示触控快捷栏并执行返回、主页、最近任务等操作。请在系统设置中找到“Z Flip5 外屏助手”并允许。")
            .setNegativeButton("取消", (d, w) -> { prefs.setPendingEnable(false); prefs.setEnabled(false); })
            .setPositiveButton("前往设置", (d, w) -> { prefs.setPendingEnable(true); startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); })
            .show();
    }

    private boolean isAccessibilityEnabled() {
        AccessibilityManager manager = (AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);
        if (manager == null || !manager.isEnabled()) return false;
        List<AccessibilityServiceInfo> enabled = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
        String expected = new ComponentName(this, AssistantService.class).flattenToString();
        for (AccessibilityServiceInfo info : enabled) {
            if (info.getResolveInfo() != null && info.getResolveInfo().serviceInfo != null) {
                ComponentName actual = new ComponentName(info.getResolveInfo().serviceInfo.packageName, info.getResolveInfo().serviceInfo.name);
                if (expected.equals(actual.flattenToString())) return true;
            }
        }
        return false;
    }

    @Override protected void onResume() {
        super.onResume();
        if (assistantSwitch == null) return;
        boolean accessibilityEnabled = isAccessibilityEnabled();
        if (prefs.pendingEnable()) {
            prefs.setPendingEnable(false);
            prefs.setEnabled(accessibilityEnabled);
        }
        boolean enabled = prefs.enabled() && accessibilityEnabled;
        if (prefs.enabled() && !enabled) prefs.setEnabled(false);
        changing = true; assistantSwitch.setChecked(enabled); changing = false;
        if (enabled) AssistantService.requestRefresh(this);
    }

    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + .5f); }
}
