package com.mascgaici.outerassistant;

import android.content.Context;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowInsets;
import android.view.WindowManager;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class DisplayDiagnostics {
    private DisplayDiagnostics(){}
    static String collect(Context context){
        StringBuilder out=new StringBuilder();
        out.append("Z Flip5 OuterAssistant display diagnostics v3\n");
        out.append("Collected: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z",Locale.US).format(new Date())).append('\n');
        out.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" / ").append(Build.DEVICE).append('\n');
        out.append("Android: ").append(Build.VERSION.RELEASE).append(" API ").append(Build.VERSION.SDK_INT).append('\n');
        out.append("App: ").append(context.getPackageName()).append('\n');
        appendMetrics(out,"appDefaultResources",context.getResources().getDisplayMetrics(),context.getResources().getConfiguration());
        if(context instanceof Activity && Build.VERSION.SDK_INT>=30){
            Display active=((Activity)context).getDisplay();
            out.append("currentActivityDisplayId=").append(active==null?"unavailable":active.getDisplayId()).append('\n');
            out.append("currentActivityDisplayName=").append(active==null?"unavailable":active.getName()).append('\n');
            if(active!=null){
                out.append("currentActivityDisplayState=").append(active.getState()).append(" rotation=").append(active.getRotation()).append('\n');
                Point activeSize=new Point();active.getRealSize(activeSize);
                out.append("currentActivityDisplayRealSize=").append(activeSize.x).append('x').append(activeSize.y).append('\n');
                try{
                    android.view.WindowMetrics activeMetrics=((Activity)context).getWindowManager().getCurrentWindowMetrics();
                    out.append("currentActivityWindowBounds=").append(activeMetrics.getBounds().flattenToString()).append('\n');
                    WindowInsets activeInsets=activeMetrics.getWindowInsets();
                    out.append("currentActivityWindowInsets=").append(activeInsets.getSystemWindowInsets()).append(" cutout=");
                    out.append(activeInsets.getDisplayCutout()==null?"none":rects(activeInsets.getDisplayCutout().getBoundingRects())).append('\n');
                }catch(RuntimeException windowError){
                    out.append("currentActivityWindowMetricsError=").append(windowError.getClass().getSimpleName()).append(':').append(windowError.getMessage()).append('\n');
                }
            }
        }else out.append("currentActivityDisplayId=not_available_on_this_api_or_context\n");
        DisplayManager dm=(DisplayManager)context.getSystemService(Context.DISPLAY_SERVICE);
        if(dm==null)return out.append("DisplayManager unavailable\n").toString();
        Display[] displays=dm.getDisplays();
        out.append("Display count: ").append(displays.length).append("\n\n");
        for(Display display:displays){
            out.append("=== DISPLAY ").append(display.getDisplayId()).append(" ===\n");
            out.append("name=").append(display.getName()).append('\n');
            out.append("valid=").append(display.isValid()).append(" state=").append(display.getState()).append(" rotation=").append(display.getRotation()).append('\n');
            out.append("flags=0x").append(Integer.toHexString(display.getFlags())).append('\n');
            Point real=new Point(),logical=new Point();display.getRealSize(real);display.getSize(logical);
            out.append("realSize=").append(real.x).append('x').append(real.y).append(" logicalSize=").append(logical.x).append('x').append(logical.y).append('\n');
            DisplayMetrics displayMetrics=new DisplayMetrics();
            try{display.getMetrics(displayMetrics);appendMetrics(out,"display.getMetrics",displayMetrics,null);}catch(RuntimeException e){out.append("displayMetricsError=").append(e.getClass().getSimpleName()).append('\n');}
            DisplayMetrics realMetrics=new DisplayMetrics();
            try{display.getRealMetrics(realMetrics);appendMetrics(out,"display.getRealMetrics",realMetrics,null);}catch(RuntimeException e){out.append("realMetricsError=").append(e.getClass().getSimpleName()).append('\n');}
            Display.Mode mode=display.getMode();
            out.append("mode=").append(mode.getModeId()).append(' ').append(mode.getPhysicalWidth()).append('x').append(mode.getPhysicalHeight()).append(" @").append(mode.getRefreshRate()).append("Hz\n");
            try{
                Context dc=context.createDisplayContext(display);
                appendMetrics(out,"displayContextResources",dc.getResources().getDisplayMetrics(),dc.getResources().getConfiguration());
                if(Build.VERSION.SDK_INT>=30){
                    Context wc=dc.createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,null);
                    appendMetrics(out,"accessibilityOverlayWindowContext",wc.getResources().getDisplayMetrics(),wc.getResources().getConfiguration());
                    WindowManager wm=wc.getSystemService(WindowManager.class);
                    android.view.WindowMetrics metrics=wm.getMaximumWindowMetrics();
                    Rect bounds=metrics.getBounds();
                    out.append("maxWindowBounds=").append(bounds.flattenToString()).append('\n');
                    WindowInsets wi=metrics.getWindowInsets();
                    out.append("systemInsets=").append(wi.getSystemWindowInsets()).append(" stableInsets=").append(wi.getStableInsets()).append('\n');
                    if(wi.getDisplayCutout()!=null){
                        android.view.DisplayCutout cut=wi.getDisplayCutout();
                        out.append("windowCutoutSafeInsets=").append(cut.getSafeInsetLeft()).append(',').append(cut.getSafeInsetTop()).append(',').append(cut.getSafeInsetRight()).append(',').append(cut.getSafeInsetBottom()).append('\n');
                        out.append("windowCutoutBounds=").append(rects(cut.getBoundingRects())).append('\n');
                    }else out.append("windowCutout=none\n");
                }
            }catch(Exception e){out.append("windowMetricsError=").append(e.getClass().getSimpleName()).append(':').append(e.getMessage()).append('\n');}
            if(Build.VERSION.SDK_INT>=31)try{
                android.view.DisplayCutout cut=display.getCutout();
                if(cut==null)out.append("displayCutout=none\n");
                else out.append("displayCutoutSafeInsets=").append(cut.getSafeInsetLeft()).append(',').append(cut.getSafeInsetTop()).append(',').append(cut.getSafeInsetRight()).append(',').append(cut.getSafeInsetBottom()).append(" bounds=").append(rects(cut.getBoundingRects())).append('\n');
            }catch(Exception e){out.append("displayCutoutError=").append(e.getMessage()).append('\n');}
            out.append('\n');
        }
        out.append("Note: Android apps cannot read the shell-only 'wm size'/'wm density' overrides directly; the report includes app, display and real-display metrics so those values can be compared.\n");
        out.append("No serial number, account identifier, notification content or installed-app list is included.\n");
        return out.toString();
    }
    private static void appendMetrics(StringBuilder out,String label,DisplayMetrics m,Configuration c){
        out.append(label).append(": widthPixels=").append(m.widthPixels).append(" heightPixels=").append(m.heightPixels)
            .append(" density=").append(m.density).append(" densityDpi=").append(m.densityDpi)
            .append(" scaledDensity=").append(m.scaledDensity).append(" xdpi=").append(m.xdpi).append(" ydpi=").append(m.ydpi);
        if(c!=null)out.append(" configurationDensityDpi=").append(c.densityDpi).append(" fontScale=").append(c.fontScale);
        out.append('\n');
    }
    private static String rects(java.util.List<Rect> rects){
        StringBuilder b=new StringBuilder("[");
        for(int i=0;i<rects.size();i++){if(i>0)b.append(';');b.append(rects.get(i).flattenToString());}
        return b.append(']').toString();
    }
}
