package com.mascgaici.outerassistant;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.app.ActivityOptions;
import android.content.pm.ResolveInfo;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import java.util.ArrayList;
import java.util.List;

public final class AssistantService extends AccessibilityService implements DisplayManager.DisplayListener {
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static AssistantService instance;
    private DisplayManager displays;
    private WindowManager windows;
    private CoverHomeView home;
    private NotchBarView shortcutBar;
    private String geometrySignature="";
    private String launcherPackage="";
    private boolean launcherForeground=false;
    private long retryDelayMs=250;
    private final Runnable reconcileTask=this::reconcile;

    public static void requestRefresh(Context context){
        AssistantService s=instance;
        if(s!=null)MAIN.post(()->{if(instance!=s)return;s.geometrySignature="";s.scheduleReconcile();});
    }

    public static void launchOnCover(String packageName,int displayId){
        AssistantService s=instance;
        if(s==null)return;
        // The launcher is an overlay above the system home. Remove it before
        // starting a real activity so it can never cover or steal that app's UI.
        s.launcherForeground=false;
        MAIN.post(s::removeOverlays);
        try{
            Intent launch=s.getPackageManager().getLaunchIntentForPackage(packageName);
            if(launch==null)return;
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Display target=s.displays==null?null:s.displays.getDisplay(displayId);
            if(target==null){s.startActivity(launch);return;}
            ActivityOptions options=ActivityOptions.makeBasic();
            if(Build.VERSION.SDK_INT>=26)options.setLaunchDisplayId(displayId);
            s.createDisplayContext(target).startActivity(launch,options.toBundle());
        }catch(Exception first){
            try{
                Intent launch=s.getPackageManager().getLaunchIntentForPackage(packageName);
                if(launch!=null){launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);s.startActivity(launch);}
            }catch(Exception ignored){}
        }
    }

    public static void performShortcut(int action){
        AssistantService s=instance;if(s==null)return;
        switch(action){
            case 0:s.performGlobalAction(GLOBAL_ACTION_BACK);break;
            case 1:s.performGlobalAction(GLOBAL_ACTION_HOME);break;
            case 2:s.performGlobalAction(GLOBAL_ACTION_RECENTS);break;
            case 3:s.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);break;
            case 4:s.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);break;
        }
    }

    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        if(displays!=null)try{displays.unregisterDisplayListener(this);}catch(RuntimeException ignored){}
        removeOverlays();
        instance=this;
        displays=getSystemService(DisplayManager.class);
        if(displays!=null)displays.registerDisplayListener(this,MAIN);
        try{
            Intent homeIntent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri=getPackageManager().resolveActivity(homeIntent,0);
            launcherPackage=ri!=null&&ri.activityInfo!=null?ri.activityInfo.packageName:"com.sec.android.app.launcher";
        }catch(RuntimeException ignored){launcherPackage="com.sec.android.app.launcher";}
        launcherForeground=false;
        scheduleReconcile();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(event==null||event.getPackageName()==null)return;
        String pkg=event.getPackageName().toString();
        boolean isHome=!launcherPackage.isEmpty()&&launcherPackage.equals(pkg);
        if(isHome!=launcherForeground){
            launcherForeground=isHome;
            scheduleReconcile();
        }
    }

    @Override public void onInterrupt(){scheduleReconcile();}

    @Override public boolean onUnbind(Intent intent){
        MAIN.removeCallbacks(reconcileTask);
        if(displays!=null)try{displays.unregisterDisplayListener(this);}catch(RuntimeException ignored){}
        removeOverlays();
        if(instance==this)instance=null;
        displays=null;launcherForeground=false;
        return super.onUnbind(intent);
    }

    @Override public void onDisplayAdded(int id){scheduleReconcile();}
    @Override public void onDisplayRemoved(int id){scheduleReconcile();}
    @Override public void onDisplayChanged(int id){scheduleReconcile();}
    @Override public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);scheduleReconcile();}

    private void scheduleReconcile(){retryDelayMs=250;MAIN.removeCallbacks(reconcileTask);MAIN.postDelayed(reconcileTask,90);}
    private void scheduleRetry(){MAIN.removeCallbacks(reconcileTask);MAIN.postDelayed(reconcileTask,retryDelayMs);retryDelayMs=Math.min(8000,retryDelayMs*2);}

    private void reconcile(){
        if(instance!=this)return;
        if(!new AssistantPrefs(this).enabled()||!launcherForeground){removeOverlays();return;}
        Display d=chooseCoverDisplay();
        if(d==null||d.getState()!=Display.STATE_ON){removeOverlays();return;}
        Point size=new Point();d.getRealSize(size);int rotation=d.getRotation();
        if(size.x<=0||size.y<=0){removeOverlays();scheduleRetry();return;}
        Context base=createDisplayContext(d);
        List<Rect> cutouts=readCutouts(d);
        Rect lane=chooseCutoutLane(size.x,size.y,cutouts,base.getResources().getDisplayMetrics().density);
        String sig=d.getDisplayId()+":"+size.x+"x"+size.y+":"+rotation+":"+base.getResources().getDisplayMetrics().density+":"+cutouts.toString()+":"+lane;
        if(sig.equals(geometrySignature)&&home!=null&&home.isAttachedToWindow())return;
        removeOverlays();
        Context dc=base;
        if(Build.VERSION.SDK_INT>=30)dc=dc.createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,null);
        windows=dc.getSystemService(WindowManager.class);
        home=new CoverHomeView(dc,d.getDisplayId());
        WindowManager.LayoutParams full=new WindowManager.LayoutParams(size.x,size.y,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS|WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,PixelFormat.TRANSLUCENT);
        full.gravity=Gravity.TOP|Gravity.LEFT;full.x=0;full.y=0;
        if(Build.VERSION.SDK_INT>=30){full.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;full.setFitInsetsTypes(0);}
        full.setTitle("Z Flip5 外屏助手桌面");
        try{
            windows.addView(home,full);
            if(lane!=null&&lane.width()>0&&lane.height()>0){
                shortcutBar=new NotchBarView(dc);
                WindowManager.LayoutParams barLp=new WindowManager.LayoutParams(lane.width(),lane.height(),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS|WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,PixelFormat.TRANSLUCENT);
                barLp.gravity=Gravity.TOP|Gravity.LEFT;barLp.x=lane.left;barLp.y=lane.top;
                if(Build.VERSION.SDK_INT>=30){barLp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;barLp.setFitInsetsTypes(0);}
                barLp.setTitle("Z Flip5 外屏助手缺口快捷栏");
                windows.addView(shortcutBar,barLp);
            }
            geometrySignature=sig;retryDelayMs=250;
        }catch(RuntimeException ex){removeOverlays();scheduleRetry();}
    }

    private Display chooseCoverDisplay(){
        Display[] all=displays.getDisplays();
        List<Display> candidates=new ArrayList<>();
        List<Integer> scores=new ArrayList<>();
        for(Display d:all){
            if(d.getDisplayId()==Display.DEFAULT_DISPLAY||!d.isValid()||(d.getFlags()&Display.FLAG_PRIVATE)!=0)continue;
            Display.Mode m=d.getMode();int w=m.getPhysicalWidth(),h=m.getPhysicalHeight(),shortSide=Math.min(w,h),longSide=Math.max(w,h);
            float ratio=shortSide/(float)Math.max(1,longSide);
            if(shortSide<600||longSide>1100||ratio<.70f||ratio>1f||(long)w*h>1500000L)continue;
            String name=d.getName()==null?"":d.getName().toLowerCase(java.util.Locale.ROOT);
            int score=(readCutouts(d).isEmpty()?0:2)+(name.contains("built-in")||name.contains("cover")||name.contains("内置")?1:0);
            candidates.add(d);scores.add(score);
        }
        if(!candidates.isEmpty()){
            int best=Integer.MIN_VALUE,index=-1;boolean tie=false;
            for(int i=0;i<scores.size();i++){int v=scores.get(i);if(v>best){best=v;index=i;tie=false;}else if(v==best)tie=true;}
            if(!tie)return candidates.get(index);
        }
        // On some One UI fold states the cover panel is exposed as the
        // default display rather than a second logical display. Accept it
        // only when its live geometry is cover-sized and nearly square.
        Display primary=displays.getDisplay(Display.DEFAULT_DISPLAY);
        if(primary!=null&&primary.isValid()&&primary.getState()==Display.STATE_ON){
            Point p=new Point();primary.getRealSize(p);
            int shortSide=Math.min(p.x,p.y),longSide=Math.max(p.x,p.y);
            float ratio=shortSide/(float)Math.max(1,longSide);
            if(shortSide>=600&&longSide<=1100&&ratio>=.70f&&ratio<=1f)return primary;
        }
        return null;
    }

    private List<Rect> readCutouts(Display d){
        List<Rect> out=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=31)try{android.view.DisplayCutout c=d.getCutout();if(c!=null)for(Rect r:c.getBoundingRects())out.add(new Rect(r));}catch(RuntimeException ignored){}
        if(!out.isEmpty())return out;
        try{Context dc=createDisplayContext(d);if(Build.VERSION.SDK_INT>=30){
            WindowManager wm=dc.createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,null).getSystemService(WindowManager.class);
            WindowInsets wi=wm.getMaximumWindowMetrics().getWindowInsets();if(wi.getDisplayCutout()!=null)for(Rect r:wi.getDisplayCutout().getBoundingRects())out.add(new Rect(r));
        }}catch(RuntimeException ignored){}
        return out;
    }

    private Rect chooseCutoutLane(int w,int h,List<Rect> cutouts,float density){
        Rect best=null;long bestArea=-1;
        for(Rect c:cutouts){
            if(c.top==0&&c.height()<h/3){Rect l=new Rect(0,0,c.left,c.height()),r=new Rect(c.right,0,w,c.height()),v=l.width()>=r.width()?l:r;if(laneUsable(v,density)&&area(v)>bestArea){best=v;bestArea=area(v);}}
            if(c.bottom>=h&&c.height()<h/3){Rect l=new Rect(0,c.top,c.left,h),r=new Rect(c.right,c.top,w,h),v=l.width()>=r.width()?l:r;if(laneUsable(v,density)&&area(v)>bestArea){best=v;bestArea=area(v);}}
            if(c.left==0&&c.width()<w/3){Rect t=new Rect(0,0,c.width(),c.top),b=new Rect(0,c.bottom,c.width(),h),v=t.height()>=b.height()?t:b;if(laneUsable(v,density)&&area(v)>bestArea){best=v;bestArea=area(v);}}
            if(c.right>=w&&c.width()<w/3){Rect t=new Rect(c.left,0,w,c.top),b=new Rect(c.left,c.bottom,w,h),v=t.height()>=b.height()?t:b;if(laneUsable(v,density)&&area(v)>bestArea){best=v;bestArea=area(v);}}
        }return best;
    }

    private boolean laneUsable(Rect r,float d){return r.width()>=Math.round(90*d)&&r.height()>=Math.round(14*d);}
    private long area(Rect r){return (long)r.width()*r.height();}

    private void removeOverlays(){
        if(windows!=null){
            if(shortcutBar!=null)try{if(shortcutBar.isAttachedToWindow())windows.removeViewImmediate(shortcutBar);}catch(RuntimeException ignored){}
            if(home!=null)try{if(home.isAttachedToWindow())windows.removeViewImmediate(home);}catch(RuntimeException ignored){}
        }
        shortcutBar=null;home=null;geometrySignature="";
    }

    @Override public void onDestroy(){
        MAIN.removeCallbacks(reconcileTask);
        if(displays!=null)displays.unregisterDisplayListener(this);
        removeOverlays();if(instance==this)instance=null;super.onDestroy();
    }
}
