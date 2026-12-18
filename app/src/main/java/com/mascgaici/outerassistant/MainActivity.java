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
import android.widget.SeekBar;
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
        subtitle.setText("专为 Z Flip5 外屏优化 · 缺口快捷栏自动定位");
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
        assistantSwitch.setOnLongClickListener(v -> { showCustomization(); return true; });
        root.addView(assistantSwitch, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(this);
        hint.setText("长按开关可调整按钮数量和图标大小");
        hint.setTextColor(Color.rgb(121, 153, 190));
        hint.setTextSize(12);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.topMargin = dp(24);
        root.addView(hint, fp);
        setContentView(root);
    }

    private void showCustomization() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(8), dp(20), dp(4));

        TextView countLabel = new TextView(this);
        countLabel.setText("按钮数量：" + prefs.buttonCount() + " 个");
        countLabel.setTextColor(Color.WHITE);
        SeekBar countBar = new SeekBar(this);
        countBar.setMax(3);
        countBar.setProgress(prefs.buttonCount() - 2);
        countBar.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                countLabel.setText("按钮数量：" + (progress + 2) + " 个");
            }
        });
        panel.addView(countLabel);
        panel.addView(countBar);

        TextView sizeLabel = new TextView(this);
        sizeLabel.setText("图标大小：" + prefs.iconSizeDp() + " dp");
        sizeLabel.setTextColor(Color.WHITE);
        SeekBar sizeBar = new SeekBar(this);
        sizeBar.setMax(6);
        sizeBar.setProgress(prefs.iconSizeDp() - 8);
        sizeBar.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                sizeLabel.setText("图标大小：" + (progress + 8) + " dp");
            }
        });
        panel.addView(sizeLabel);
        panel.addView(sizeBar);

        new AlertDialog.Builder(this)
            .setTitle("快捷栏自定义")
            .setMessage("按钮按固定顺序显示：返回、主页、最近任务、通知栏、快捷设置。减少数量时保留前面的功能。")
            .setView(panel)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存", (dialog, which) -> {
                prefs.setButtonCount(countBar.getProgress() + 2);
                prefs.setIconSizeDp(sizeBar.getProgress() + 8);
                AssistantService.requestRefresh(this);
            })
            .show();
    }

    private abstract static class SimpleSeekListener implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar bar) { }
        @Override public void onStopTrackingTouch(SeekBar bar) { }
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
