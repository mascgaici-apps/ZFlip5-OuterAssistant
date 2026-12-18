package com.mascgaici.outerassistant;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.BatteryManager;
import android.view.MotionEvent;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Full-bleed cover launcher surface; intentionally has no surrounding card or frame. */
final class CoverHomeView extends View {
    private static final int PAGE_SIZE=12, COLUMNS=4;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<AppEntry> apps=new ArrayList<>();
    private final int displayId;
    private final float density;
    private final int[] dockActions;
    private final int dockIconSize;
    private float downX,downY;
    private int page=0;
    private static final class AppEntry {
        final String packageName,label; final Drawable icon;
        AppEntry(String pkg,String name,Drawable drawable){packageName=pkg;label=name;icon=drawable;}
    }
    CoverHomeView(Context context,int targetDisplayId){
        super(context);displayId=targetDisplayId;density=getResources().getDisplayMetrics().density;
        AssistantPrefs prefs=new AssistantPrefs(context);int[] order=prefs.actionOrder();boolean[] selected=prefs.selectedActions();List<Integer> dock=new ArrayList<>();for(int id:order)if(selected[id]&&dock.size()<prefs.buttonCount())dock.add(id);dockActions=new int[dock.size()];for(int i=0;i<dock.size();i++)dockActions[i]=dock.get(i);dockIconSize=prefs.iconSizeDp();
        setLayerType(View.LAYER_TYPE_HARDWARE,null);setClickable(true);setFocusable(false);
        loadApps();setContentDescription("外屏桌面，左右滑动切换应用页");
    }
    private void loadApps(){
        PackageManager pm=getContext().getPackageManager();
        Intent query=new Intent(Intent.ACTION_MAIN,null);query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found=pm.queryIntentActivities(query,0);Set<String> seen=new HashSet<>();
        for(ResolveInfo ri:found){
            String pkg=ri.activityInfo==null?null:ri.activityInfo.packageName;
            if(pkg==null||pkg.equals(getContext().getPackageName())||!seen.add(pkg))continue;
            try{apps.add(new AppEntry(pkg,ri.loadLabel(pm).toString(),ri.loadIcon(pm)));}catch(RuntimeException ignored){}
        }
        Collections.sort(apps,Comparator.comparing(a->a.label.toLowerCase(Locale.ROOT)));
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth(),h=getHeight(),d=density;
        c.drawColor(Color.rgb(8,10,16));
        p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        p.setTextSize(42*d);c.drawText(new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()),24*d,67*d,p);
        p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(12*d);p.setColor(0xffb8c1d1);
        String date=new SimpleDateFormat("M月d日 EEEE",Locale.getDefault()).format(new Date());
        c.drawText(date,26*d,91*d,p);
        int battery=readBattery();
        String status=battery>=0?battery+"%":"";
        p.setTextAlign(Paint.Align.RIGHT);p.setColor(0xffd6dbe5);p.setTextSize(12*d);c.drawText(status,w-24*d,36*d,p);p.setTextAlign(Paint.Align.LEFT);
        float top=111*d,cellW=w/COLUMNS,cellH=61*d,iconSize=34*d;
        int start=page*PAGE_SIZE,end=Math.min(apps.size(),start+PAGE_SIZE);
        for(int i=start;i<end;i++){
            int local=i-start,row=local/COLUMNS,col=local%COLUMNS;
            float cx=cellW*(col+.5f),cy=top+row*cellH+iconSize*.48f;
            Drawable icon=apps.get(i).icon;
            if(icon!=null){int left=Math.round(cx-iconSize/2),tt=Math.round(cy-iconSize/2);icon.setBounds(left,tt,left+Math.round(iconSize),tt+Math.round(iconSize));icon.draw(c);}
            p.setColor(Color.WHITE);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(10.5f*d);p.setTextAlign(Paint.Align.CENTER);
            String label=apps.get(i).label; if(label.length()>8)label=label.substring(0,7)+"…";
            c.drawText(label,cx,top+row*cellH+iconSize+18*d,p);
        }
        p.setTextAlign(Paint.Align.CENTER);p.setColor(0xff8993a4);p.setTextSize(9*d);
        int pages=Math.max(1,(apps.size()+PAGE_SIZE-1)/PAGE_SIZE);
        for(int i=0;i<pages;i++){float x=w/2f+(i-(pages-1)/2f)*12*d;p.setColor(i==page?Color.WHITE:0xff566071);c.drawCircle(x,h-49*d,i==page?3*d:2*d,p);}
        drawDock(c,w,h,d);
        postInvalidateDelayed(1000);
    }
    private void drawDock(Canvas c,float w,float h,float d){
        float y=h-23*d;String[] glyphs={"‹","⌂","▣","☰","⚙"};
        for(int i=0;i<dockActions.length;i++){
            float x=w*(i+.5f)/dockActions.length;p.setStyle(Paint.Style.FILL);p.setColor(0xff202938);c.drawCircle(x,y,17*d,p);
            p.setColor(Color.WHITE);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(Math.max(12,Math.min(25,dockIconSize*1.1f))*d);
            c.drawText(glyphs[dockActions[i]],x,y+8*d,p);
        }
    }
    private int readBattery(){try{BatteryManager b=(BatteryManager)getContext().getSystemService(Context.BATTERY_SERVICE);return b==null?-1:b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);}catch(RuntimeException e){return -1;}}
    @Override public boolean onTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:downX=e.getX();downY=e.getY();return true;
            case MotionEvent.ACTION_UP:
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(Math.abs(dx)>Math.max(36*density,getWidth()*.10f)&&Math.abs(dx)>Math.abs(dy)){
                    int pages=Math.max(1,(apps.size()+PAGE_SIZE-1)/PAGE_SIZE);
                    page=Math.max(0,Math.min(pages-1,page+(dx<0?1:-1)));invalidate();return true;
                }
                float w=getWidth(),h=getHeight(),d=density;
                if(e.getY()>h-48*d){
                    if(dockActions.length>0){int index=Math.min(dockActions.length-1,Math.max(0,(int)(e.getX()/(w/dockActions.length))));AssistantService.performShortcut(dockActions[index]);}
                    return true;
                }
                float top=111*d,cellW=w/COLUMNS,cellH=61*d,iconSize=34*d;
                int col=Math.min(COLUMNS-1,Math.max(0,(int)(e.getX()/cellW)));
                int row=(int)((e.getY()-top)/cellH);
                if(row>=0&&row<3){
                    int index=page*PAGE_SIZE+row*COLUMNS+col;
                    if(index<apps.size())AssistantService.launchOnCover(apps.get(index).packageName,displayId);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:return true;
            default:return true;
        }
    }
}
