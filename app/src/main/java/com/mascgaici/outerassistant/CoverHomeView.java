package com.mascgaici.outerassistant;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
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

/** Pixel-adaptive launcher with a distinct home surface and app drawer. */
final class CoverHomeView extends View {
    private static final int PAGE_SIZE=12,COLUMNS=4,HOME_COUNT=8;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<AppEntry> apps=new ArrayList<>();
    private final int displayId;
    private float downX,downY,gridTop,rowHeight,iconSize;
    private int page=0;
    private boolean drawerOpen=false;
    private static final class AppEntry {
        final String packageName,label;final Drawable icon;
        AppEntry(String pkg,String name,Drawable drawable){packageName=pkg;label=name;icon=drawable;}
    }
    CoverHomeView(Context context,int targetDisplayId){
        super(context);displayId=targetDisplayId;setLayerType(View.LAYER_TYPE_HARDWARE,null);
        setClickable(true);setFocusable(false);loadApps();setContentDescription("外屏启动器，桌面与应用中心可上下滑动切换");
    }
    private void loadApps(){
        PackageManager pm=getContext().getPackageManager();Intent q=new Intent(Intent.ACTION_MAIN,null);q.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found=pm.queryIntentActivities(q,0);Set<String> seen=new HashSet<>();
        for(ResolveInfo ri:found){String pkg=ri.activityInfo==null?null:ri.activityInfo.packageName;
            if(pkg==null||pkg.equals(getContext().getPackageName())||!seen.add(pkg))continue;
            try{apps.add(new AppEntry(pkg,ri.loadLabel(pm).toString(),ri.loadIcon(pm)));}catch(RuntimeException ignored){}
        }
        Collections.sort(apps,Comparator.comparing(a->a.label.toLowerCase(Locale.ROOT)));
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth(),h=getHeight();c.drawColor(Color.rgb(8,10,16));
        float side=Math.max(18f,w*.035f);
        p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        p.setTextAlign(Paint.Align.LEFT);p.setTextSize(w*(drawerOpen?.055f:.085f));
        c.drawText(new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()),side,h*(drawerOpen?.075f:.105f),p);
        p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(w*.027f);p.setColor(0xffb8c1d1);
        c.drawText(new SimpleDateFormat("M月d日 EEEE",Locale.getDefault()).format(new Date()),side,h*(drawerOpen?.115f:.145f),p);
        int battery=readBattery();p.setTextAlign(Paint.Align.RIGHT);p.setColor(0xffd6dbe5);p.setTextSize(w*.026f);
        c.drawText(battery>=0?battery+"%":"",w-side,h*.075f,p);p.setTextAlign(Paint.Align.LEFT);
        if(drawerOpen)drawAppGrid(c,w,h,side,true);
        else drawHome(c,w,h,side);
        postInvalidateDelayed(1000);
    }
    private void drawHome(Canvas c,float w,float h,float side){
        p.setColor(0xffdce4f2);p.setTextSize(w*.034f);p.setTextAlign(Paint.Align.LEFT);
        c.drawText("外屏桌面",side,h*.225f,p);
        gridTop=h*.285f;rowHeight=h*.205f;iconSize=Math.min(w*.175f,rowHeight*.62f);
        drawIcons(c,w,gridTop,rowHeight,0,Math.min(HOME_COUNT,apps.size()),4,iconSize);
        p.setTextAlign(Paint.Align.CENTER);p.setColor(0xffaeb9ca);p.setTextSize(w*.028f);
        c.drawText("上滑打开应用中心",w/2f,h*.82f,p);
        p.setColor(0xff6d788a);c.drawRoundRect(w*.43f,h*.865f,w*.57f,h*.875f,h*.01f,h*.01f,p);
    }
    private void drawAppGrid(Canvas c,float w,float h,float side,boolean drawer){
        p.setColor(0xffdce4f2);p.setTextSize(w*.034f);p.setTextAlign(Paint.Align.LEFT);
        c.drawText("全部应用",side,h*.165f,p);
        gridTop=h*.205f;rowHeight=(h-gridTop-h*.105f)/3f;iconSize=Math.min(w*.155f,rowHeight*.60f);
        int start=page*PAGE_SIZE,end=Math.min(apps.size(),start+PAGE_SIZE);
        drawIcons(c,w,gridTop,rowHeight,start,end,COLUMNS,iconSize);
        int pages=Math.max(1,(apps.size()+PAGE_SIZE-1)/PAGE_SIZE);p.setTextAlign(Paint.Align.CENTER);
        float dotY=h*.925f;
        for(int i=0;i<pages;i++){float x=w/2f+(i-(pages-1)/2f)*Math.max(12f,w*.016f);
            p.setColor(i==page?Color.WHITE:0xff566071);c.drawCircle(x,dotY,i==page?Math.max(3f,w*.005f):Math.max(2f,w*.003f),p);}
        p.setColor(0xffaeb9ca);p.setTextSize(w*.022f);c.drawText("下滑返回桌面",w/2f,h*.975f,p);
    }
    private void drawIcons(Canvas c,float w,float top,float rowH,int start,int end,int columns,float size){
        float cell=w/columns;
        for(int i=start;i<end;i++){
            int local=i-start,row=local/columns,col=local%columns;float cx=cell*(col+.5f),base=top+row*rowH,cy=base+rowH*.38f;
            Drawable icon=apps.get(i).icon;if(icon!=null){int l=Math.round(cx-size/2),t=Math.round(cy-size/2);
                icon.setBounds(l,t,l+Math.round(size),t+Math.round(size));icon.draw(c);}
            p.setColor(Color.WHITE);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
            p.setTextSize(Math.max(15f,w*.027f));p.setTextAlign(Paint.Align.CENTER);
            String label=apps.get(i).label;float max=cell*.88f;
            while(label.length()>2&&p.measureText(label)>max)label=label.substring(0,label.length()-1);
            if(!label.equals(apps.get(i).label))label+="…";c.drawText(label,cx,base+rowH*.78f,p);
        }
    }
    private int readBattery(){try{BatteryManager b=(BatteryManager)getContext().getSystemService(Context.BATTERY_SERVICE);return b==null?-1:b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);}catch(RuntimeException e){return -1;}}
    @Override public boolean onTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:downX=e.getX();downY=e.getY();return true;
            case MotionEvent.ACTION_UP:
                float dx=e.getX()-downX,dy=e.getY()-downY;float w=getWidth(),h=getHeight();
                if(Math.abs(dy)>Math.max(36f,h*.07f)&&Math.abs(dy)>Math.abs(dx)){
                    if(dy<0){drawerOpen=true;page=0;}else if(drawerOpen){drawerOpen=false;page=0;}
                    invalidate();return true;
                }
                if(Math.abs(dx)>Math.max(36f,w*.10f)&&Math.abs(dx)>Math.abs(dy)&&drawerOpen){
                    int pages=Math.max(1,(apps.size()+PAGE_SIZE-1)/PAGE_SIZE);page=Math.max(0,Math.min(pages-1,page+(dx<0?1:-1)));invalidate();return true;
                }
                if(Math.abs(dx)>20f||Math.abs(dy)>20f)return true;
                int index=-1;
                if(drawerOpen&&e.getY()>=gridTop&&e.getY()<h*.89f){
                    int col=Math.min(3,Math.max(0,(int)(e.getX()/(w/4f))));int row=(int)((e.getY()-gridTop)/rowHeight);
                    if(row>=0&&row<3)index=page*PAGE_SIZE+row*4+col;
                }else if(!drawerOpen&&e.getY()>=gridTop&&e.getY()<h*.76f){
                    int col=Math.min(3,Math.max(0,(int)(e.getX()/(w/4f))));int row=(int)((e.getY()-gridTop)/rowHeight);
                    if(row>=0&&row<2)index=row*4+col;
                }
                if(index>=0&&index<apps.size())AssistantService.launchOnCover(apps.get(index).packageName,displayId);
                return true;
            case MotionEvent.ACTION_CANCEL:return true;
            default:return true;
        }
    }
}
