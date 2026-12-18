package com.mascgaici.outerassistant;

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

/** Full-screen launcher. The cutout shortcut lane is a separate overlay managed by AssistantService. */
final class CoverHomeView extends View {
    private static final int PAGE_SIZE=12, COLUMNS=4;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<AppEntry> apps=new ArrayList<>();
    private final int displayId;
    private float downX,downY;
    private int page=0;
    private float gridTop,rowHeight,iconSize,labelSize;
    private static final class AppEntry {
        final String packageName,label; final Drawable icon;
        AppEntry(String pkg,String name,Drawable drawable){packageName=pkg;label=name;icon=drawable;}
    }
    CoverHomeView(Context context,int targetDisplayId){
        super(context);displayId=targetDisplayId;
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
        super.onDraw(c);float w=getWidth(),h=getHeight();
        c.drawColor(Color.rgb(8,10,16));
        // Geometry is calculated in physical view pixels, not by assuming 360 dpi or a standard cover-screen dp size.
        float side=Math.max(18f,w*.035f);
        p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        p.setTextAlign(Paint.Align.LEFT);p.setTextSize(w*.085f);
        c.drawText(new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()),side,h*.105f,p);
        p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(w*.027f);p.setColor(0xffb8c1d1);
        String date=new SimpleDateFormat("M月d日 EEEE",Locale.getDefault()).format(new Date());
        c.drawText(date,side,h*.145f,p);
        int battery=readBattery();
        p.setTextAlign(Paint.Align.RIGHT);p.setColor(0xffd6dbe5);p.setTextSize(w*.026f);
        c.drawText(battery>=0?battery+"%":"",w-side,h*.075f,p);p.setTextAlign(Paint.Align.LEFT);

        gridTop=h*.19f;
        float bottomReserve=h*.145f;rowHeight=(h-gridTop-bottomReserve)/3f;
        iconSize=Math.min(w*.145f,rowHeight*.60f);
        labelSize=Math.max(15f,w*.027f);
        int start=page*PAGE_SIZE,end=Math.min(apps.size(),start+PAGE_SIZE);
        for(int i=start;i<end;i++){
            int local=i-start,row=local/COLUMNS,col=local%COLUMNS;
            float cx=w*(col+.5f)/COLUMNS,base=gridTop+row*rowHeight;
            float cy=base+rowHeight*.39f;
            Drawable icon=apps.get(i).icon;
            if(icon!=null){
                int left=Math.round(cx-iconSize/2),top=Math.round(cy-iconSize/2);
                icon.setBounds(left,top,left+Math.round(iconSize),top+Math.round(iconSize));icon.draw(c);
            }
            p.setColor(Color.WHITE);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(labelSize);p.setTextAlign(Paint.Align.CENTER);
            String label=apps.get(i).label;
            float maxTextW=w/COLUMNS*.88f;
            while(label.length()>2&&p.measureText(label)>maxTextW)label=label.substring(0,label.length()-1);
            if(!label.equals(apps.get(i).label))label=label+"…";
            c.drawText(label,cx,base+rowHeight*.78f,p);
        }
        p.setTextAlign(Paint.Align.CENTER);p.setColor(0xff8993a4);p.setTextSize(Math.max(8f,w*.012f));
        int pages=Math.max(1,(apps.size()+PAGE_SIZE-1)/PAGE_SIZE);
        float dotY=h*.925f;
        for(int i=0;i<pages;i++){
            float x=w/2f+(i-(pages-1)/2f)*Math.max(12f,w*.016f);
            p.setColor(i==page?Color.WHITE:0xff566071);c.drawCircle(x,dotY,i==page?Math.max(3f,w*.005f):Math.max(2f,w*.003f),p);
        }
        postInvalidateDelayed(1000);
    }
    private int readBattery(){try{BatteryManager b=(BatteryManager)getContext().getSystemService(Context.BATTERY_SERVICE);return b==null?-1:b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);}catch(RuntimeException e){return -1;}}
    @Override public boolean onTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:downX=e.getX();downY=e.getY();return true;
            case MotionEvent.ACTION_UP:
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(Math.abs(dx)>Math.max(36f,getWidth()*.10f)&&Math.abs(dx)>Math.abs(dy)){
                    int pages=Math.max(1,(apps.size()+PAGE_SIZE-1)/PAGE_SIZE);
                    page=Math.max(0,Math.min(pages-1,page+(dx<0?1:-1)));invalidate();return true;
                }
                if(Math.abs(dx)>20f||Math.abs(dy)>20f)return true;
                float w=getWidth(),h=getHeight();
                if(e.getY()>=gridTop&&e.getY()<h*.855f){
                    int col=Math.min(COLUMNS-1,Math.max(0,(int)(e.getX()/(w/COLUMNS))));
                    int row=(int)((e.getY()-gridTop)/rowHeight);
                    if(row>=0&&row<3){
                        int index=page*PAGE_SIZE+row*COLUMNS+col;
                        if(index<apps.size())AssistantService.launchOnCover(apps.get(index).packageName,displayId);
                    }
                }
                return true;
            case MotionEvent.ACTION_CANCEL:return true;
            default:return true;
        }
    }
}
