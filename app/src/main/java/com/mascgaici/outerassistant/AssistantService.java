package com.mascgaici.outerassistant;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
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
    private DisplayManager displays; private WindowManager windows; private NotchBarView bar;
    private String geometrySignature="";
    private long retryDelayMs=250;
    private final Runnable reconcileTask=this::reconcile;
    public static void requestRefresh(Context context){AssistantService s=instance;if(s!=null)MAIN.post(()->{if(instance!=s)return;s.geometrySignature="";s.scheduleReconcile();});}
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
        removeBar();
        instance=this;
        displays=getSystemService(DisplayManager.class);
        if(displays!=null)displays.registerDisplayListener(this,MAIN);
        scheduleReconcile();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){}
    @Override public void onInterrupt(){scheduleReconcile();}
    @Override public boolean onUnbind(Intent intent){
        MAIN.removeCallbacks(reconcileTask);
        if(displays!=null)try{displays.unregisterDisplayListener(this);}catch(RuntimeException ignored){}
        removeBar();
        if(instance==this)instance=null;
        displays=null;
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
        if(!new AssistantPrefs(this).enabled()){removeBar();return;}
        Display d=chooseCoverDisplay();if(d==null||d.getState()!=Display.STATE_ON){removeBar();return;}
        Point size=new Point();d.getRealSize(size);int rotation=d.getRotation();
        Rect lane=chooseCutoutLane(size.x,size.y,readCutouts(d),getDisplayDensity(d));
        if(lane==null){removeBar();scheduleRetry();return;}
        String sig=d.getDisplayId()+":"+size.x+"x"+size.y+":"+rotation+":"+lane.flattenToString();
        if(sig.equals(geometrySignature)&&bar!=null&&bar.isAttachedToWindow())return;
        removeBar();Context dc=createDisplayContext(d);
        if(Build.VERSION.SDK_INT>=30)dc=dc.createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,null);
        windows=dc.getSystemService(WindowManager.class);
        float density=dc.getResources().getDisplayMetrics().density;int margin=Math.max(2,Math.round(3*density));
        int width=Math.min(Math.max(1,lane.width()-margin*2),Math.round(300*density));
        int height=Math.min(Math.max(1,lane.height()-margin*2),Math.round(32*density));
        if(width<Math.round(5*25*density))width=Math.max(1,lane.width()-margin*2);
        int x=lane.centerX()-width/2,y=lane.centerY()-height/2;
        bar=new NotchBarView(dc);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.LEFT;lp.x=x;lp.y=y;
        if(Build.VERSION.SDK_INT>=30){lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;lp.setFitInsetsTypes(0);}
        lp.setTitle("Z Flip5 外屏助手快捷栏");
        try{windows.addView(bar,lp);geometrySignature=sig;retryDelayMs=250;}catch(RuntimeException ex){bar=null;geometrySignature="";scheduleRetry();}
    }
    private Display chooseCoverDisplay(){
        Display[] all=displays.getDisplays();List<Display> candidates=new ArrayList<>();List<Integer> scores=new ArrayList<>();
        for(Display d:all){
            if(d.getDisplayId()==Display.DEFAULT_DISPLAY||!d.isValid()||(d.getFlags()&Display.FLAG_PRIVATE)!=0)continue;
            Display.Mode m=d.getMode();int w=m.getPhysicalWidth(),h=m.getPhysicalHeight(),shortSide=Math.min(w,h),longSide=Math.max(w,h);
            float ratio=shortSide/(float)Math.max(1,longSide);
            if(shortSide<600||longSide>1100||ratio<.70f||ratio>1f||(long)w*h>1500000L)continue;
            String name=d.getName()==null?"":d.getName().toLowerCase(java.util.Locale.ROOT);
            int score=(readCutouts(d).isEmpty()?0:2)+(name.contains("built-in")||name.contains("cover")||name.contains("内置")?1:0);
            candidates.add(d);scores.add(score);
        }
        if(candidates.isEmpty())return null;int best=Integer.MIN_VALUE,index=-1;boolean tie=false;
        for(int i=0;i<scores.size();i++){int v=scores.get(i);if(v>best){best=v;index=i;tie=false;}else if(v==best)tie=true;}
        return tie?null:candidates.get(index);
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
    private float getDisplayDensity(Display d){try{return createDisplayContext(d).getResources().getDisplayMetrics().density;}catch(RuntimeException e){return getResources().getDisplayMetrics().density;}}
    private void removeBar(){if(bar!=null&&windows!=null)try{if(bar.isAttachedToWindow())windows.removeViewImmediate(bar);}catch(RuntimeException ignored){}bar=null;geometrySignature="";}
    @Override public void onDestroy(){MAIN.removeCallbacks(reconcileTask);if(displays!=null)displays.unregisterDisplayListener(this);removeBar();if(instance==this)instance=null;super.onDestroy();}
}
