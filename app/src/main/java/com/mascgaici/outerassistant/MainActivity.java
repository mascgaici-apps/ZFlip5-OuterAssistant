package com.mascgaici.outerassistant;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.ScrollView;
import android.widget.Toast;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private Switch assistantSwitch; private boolean changing; private AssistantPrefs prefs;
    private static final String[] ACTION_NAMES={"返回","主页","最近任务","通知栏","快捷设置"};
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);prefs=new AssistantPrefs(this);
        getWindow().setStatusBarColor(Color.rgb(7,24,47));getWindow().setNavigationBarColor(Color.rgb(7,24,47));buildUi();
    }
    private void buildUi(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28),dp(32),dp(28),dp(32));root.setBackgroundColor(Color.rgb(7,24,47));
        TextView title=new TextView(this);title.setText("Z Flip5 外屏助手");title.setTextColor(Color.WHITE);title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setGravity(Gravity.CENTER);root.addView(title,new LinearLayout.LayoutParams(-1,-2));
        TextView subtitle=new TextView(this);subtitle.setText("全屏外屏桌面 · 应用快捷启动与系统操作");
        subtitle.setTextColor(Color.rgb(157,190,226));subtitle.setTextSize(13);subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sub=new LinearLayout.LayoutParams(-1,-2);sub.topMargin=dp(12);sub.bottomMargin=dp(38);root.addView(subtitle,sub);
        assistantSwitch=new Switch(this);assistantSwitch.setText("开启外屏助手");assistantSwitch.setTextColor(Color.WHITE);
        assistantSwitch.setTextSize(18);assistantSwitch.setPadding(dp(4),dp(16),dp(4),dp(16));
        assistantSwitch.setChecked(prefs.enabled());assistantSwitch.setOnCheckedChangeListener(this::onToggle);
        root.addView(assistantSwitch,new LinearLayout.LayoutParams(-1,-2));
        Button settings=new Button(this);settings.setText("快捷栏设置");settings.setAllCaps(false);settings.setTextSize(16);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(18);root.addView(settings,sp);
        settings.setOnClickListener(v->showCustomization());
        TextView foot=new TextView(this);foot.setText("自定义图标、数量、大小和排列顺序");
        foot.setTextColor(Color.rgb(121,153,190));foot.setTextSize(12);foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,-2);fp.topMargin=dp(14);root.addView(foot,fp);
        setContentView(root);
    }
    private void showCustomization(){
        AssistantPrefs p=prefs;int[] order=p.actionOrder();boolean[] selected=p.selectedActions();
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(4),dp(20),dp(4));
        TextView countLabel=label("显示数量上限："+p.buttonCount()+" 个");panel.addView(countLabel);
        SeekBar count=new SeekBar(this);count.setMax(3);count.setProgress(p.buttonCount()-2);panel.addView(count);
        count.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int v,boolean u){countLabel.setText("显示数量上限："+(v+2)+" 个");}
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
        });
        TextView sizeLabel=label("图标大小："+p.iconSizeDp()+" dp");panel.addView(sizeLabel);
        SeekBar size=new SeekBar(this);size.setMax(14);size.setProgress(p.iconSizeDp()-8);panel.addView(size);
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int v,boolean u){sizeLabel.setText("图标大小："+(v+8)+" dp");}
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
        });
        TextView choose=label("选择显示的功能，并用上下箭头调整顺序");choose.setPadding(0,dp(12),0,dp(4));panel.addView(choose);
        LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);panel.addView(rows);
        TextView validation=label("");validation.setTextColor(Color.rgb(255,120,120));panel.addView(validation);
        rebuildRows(rows,order,selected);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("快捷栏设置").setView(panel)
            .setNeutralButton("检测报告",(d,w)->showDisplayDiagnostics())
            .setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int chosen=0;for(boolean b:selected)if(b)chosen++;
            if(chosen<2){validation.setText("至少选择两个快捷功能，当前选择了 "+chosen+" 个。");return;}
            p.setButtonCount(count.getProgress()+2);p.setIconSizeDp(size.getProgress()+8);
            p.setActionOrder(order);for(int i=0;i<5;i++)p.setActionSelected(i,selected[i]);
            AssistantService.requestRefresh(this);dialog.dismiss();
        }));
        dialog.show();
    }
    private void rebuildRows(LinearLayout rows,int[] order,boolean[] selected){
        rows.removeAllViews();
        for(int pos=0;pos<5;pos++){
            final int at=pos,action=order[pos];LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox cb=new CheckBox(this);cb.setText(ACTION_NAMES[action]);cb.setTextColor(Color.WHITE);cb.setChecked(selected[action]);
            cb.setOnCheckedChangeListener((b,on)->selected[action]=on);row.addView(cb,new LinearLayout.LayoutParams(0,-2,1));
            Button up=new Button(this);up.setText("↑");up.setMinWidth(dp(42));up.setOnClickListener(v->{if(at>0){int t=order[at-1];order[at-1]=order[at];order[at]=t;rebuildRows(rows,order,selected);}});row.addView(up);
            Button down=new Button(this);down.setText("↓");down.setMinWidth(dp(42));down.setOnClickListener(v->{if(at<4){int t=order[at+1];order[at+1]=order[at];order[at]=t;rebuildRows(rows,order,selected);}});row.addView(down);
            rows.addView(row);
        }
    }
    private void showDisplayDiagnostics(){
        String report=DisplayDiagnostics.collect(this);
        TextView content=new TextView(this);
        content.setText(report);
        content.setTextColor(Color.WHITE);
        content.setTextSize(11);
        content.setTypeface(Typeface.MONOSPACE);
        content.setTextIsSelectable(true);
        content.setPadding(dp(14),dp(12),dp(14),dp(12));
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        new AlertDialog.Builder(this).setTitle("外屏检测报告")
            .setView(scroll)
            .setPositiveButton("复制完整报告",(d,w)->{
                ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                if(clipboard!=null){
                    clipboard.setPrimaryClip(ClipData.newPlainText("Z Flip5 外屏检测报告",report));
                    Toast.makeText(this,"检测报告已复制，可以粘贴发送给我。",Toast.LENGTH_LONG).show();
                }
            })
            .setNegativeButton("关闭",null).show();
    }
    private void shareDisplayDiagnostics(){
        String report=DisplayDiagnostics.collect(this);
        Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT,"Z Flip5 外屏显示诊断数据");
        send.putExtra(Intent.EXTRA_TEXT,report);
        startActivity(Intent.createChooser(send,"分享外屏诊断数据"));
    }
    private TextView label(String value){TextView t=new TextView(this);t.setText(value);t.setTextColor(Color.WHITE);t.setTextSize(14);return t;}
    private void onToggle(CompoundButton button,boolean checked){
        if(changing)return;
        if(!checked){prefs.setEnabled(false);AssistantService.requestRefresh(this);return;}
        if(isAccessibilityEnabled()){prefs.setEnabled(true);prefs.setPendingEnable(false);AssistantService.requestRefresh(this);return;}
        changing=true;assistantSwitch.setChecked(false);changing=false;
        new AlertDialog.Builder(this).setTitle("需要开启无障碍服务")
            .setMessage("外屏助手需要无障碍服务，才能在外屏显示触控快捷栏并执行系统操作。请在系统设置中找到“Z Flip5 外屏助手”并允许。")
            .setNegativeButton("取消",(d,w)->{prefs.setPendingEnable(false);prefs.setEnabled(false);})
            .setPositiveButton("前往设置",(d,w)->{prefs.setPendingEnable(true);startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}).show();
    }
    private boolean isAccessibilityEnabled(){
        AccessibilityManager m=(AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);if(m==null||!m.isEnabled())return false;
        List<AccessibilityServiceInfo> list=m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
        String expected=new ComponentName(this,AssistantService.class).flattenToString();
        for(AccessibilityServiceInfo i:list)if(i.getResolveInfo()!=null&&i.getResolveInfo().serviceInfo!=null){
            ComponentName actual=new ComponentName(i.getResolveInfo().serviceInfo.packageName,i.getResolveInfo().serviceInfo.name);
            if(expected.equals(actual.flattenToString()))return true;
        }return false;
    }
    @Override protected void onResume(){
        super.onResume();if(assistantSwitch==null)return;boolean a=isAccessibilityEnabled();
        if(prefs.pendingEnable()){prefs.setPendingEnable(false);prefs.setEnabled(a);}
        boolean enabled=prefs.enabled()&&a;if(prefs.enabled()&&!enabled)prefs.setEnabled(false);
        changing=true;assistantSwitch.setChecked(enabled);changing=false;if(enabled)AssistantService.requestRefresh(this);
    }
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
}
