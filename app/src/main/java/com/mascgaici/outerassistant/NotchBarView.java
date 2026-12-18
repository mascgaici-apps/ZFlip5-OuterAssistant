package com.mascgaici.outerassistant;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Independent, borderless shortcut strip positioned beside the detected cover-display cutout. */
public final class NotchBarView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] actions;
    private final int count;
    private final int iconSizeLevel;
    private int pressedIndex=-1,downIndex=-1;
    public NotchBarView(Context context){
        super(context);
        AssistantPrefs prefs=new AssistantPrefs(context);int[] order=prefs.actionOrder();boolean[] selected=prefs.selectedActions();
        List<Integer> visible=new ArrayList<>();for(int id:order)if(selected[id]&&visible.size()<prefs.buttonCount())visible.add(id);
        actions=new int[visible.size()];for(int i=0;i<visible.size();i++)actions[i]=visible.get(i);count=actions.length;
        iconSizeLevel=prefs.iconSizeDp();
        setLayerType(View.LAYER_TYPE_HARDWARE,null);setClickable(true);setFocusable(false);
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);float w=getWidth(),h=getHeight();
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.BLACK);canvas.drawRect(0,0,w,h,paint);
        if(count==0)return;
        float cell=w/count;\n        // The cover panel reports an unusually low logical density (107 dpi on SM-F731N).\n        // Scale the user-selected icon size against the measured cutout-lane pixels,\n        // not dp, otherwise every slider position is clamped to the same oversized icon.\n        float fraction=(iconSizeLevel-8)/14f;\n        float minimumSize=h*.16f;\n        float maximumSize=Math.min(h*.36f,cell*.31f);\n        float preferredSize=h*(.18f+.20f*fraction);\n        float size=Math.max(minimumSize,Math.min(maximumSize,preferredSize));
        for(int i=0;i<count;i++){
            float cx=cell*(i+.5f),cy=h/2f;
            if(i==pressedIndex){paint.setColor(0x28FFFFFF);canvas.drawCircle(cx,cy,Math.min(cell,h)*.36f,paint);}
            drawIcon(canvas,cx,cy,size,actions[i]);
        }
    }
    private void drawIcon(Canvas c,float x,float y,float s,int action){
        paint.setColor(Color.WHITE);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(2f,s*.10f));paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        Path p=new Path();
        switch(action){
            case 0:p.moveTo(x+s*.65f,y-s*.7f);p.lineTo(x-s*.2f,y);p.lineTo(x+s*.65f,y+s*.7f);p.moveTo(x-s*.15f,y);p.lineTo(x+s*.8f,y);c.drawPath(p,paint);break;
            case 1:p.moveTo(x-s,y);p.lineTo(x,y-s*.85f);p.lineTo(x+s,y);p.moveTo(x-s*.68f,y-s*.2f);p.lineTo(x-s*.68f,y+s*.85f);p.lineTo(x+s*.68f,y+s*.85f);p.lineTo(x+s*.68f,y-s*.2f);c.drawPath(p,paint);break;
            case 2:c.drawRoundRect(x-s,y-s*.78f,x+s,y+s*.78f,s*.15f,s*.15f,paint);c.drawLine(x-s*.55f,y-s*.3f,x+s*.55f,y-s*.3f,paint);c.drawLine(x-s*.55f,y,x+s*.55f,y,paint);c.drawLine(x-s*.55f,y+s*.3f,x+s*.25f,y+s*.3f,paint);break;
            case 3:p.moveTo(x-s*.8f,y+s*.5f);p.lineTo(x-s*.55f,y+s*.2f);p.lineTo(x-s*.55f,y-s*.35f);p.quadTo(x,y-s*1.2f,x+s*.55f,y-s*.35f);p.lineTo(x+s*.55f,y+s*.2f);p.lineTo(x+s*.8f,y+s*.5f);p.close();c.drawPath(p,paint);c.drawArc(x-s*.25f,y+s*.3f,x+s*.25f,y+s*.85f,0,180,false,paint);break;
            case 4:c.drawRoundRect(x-s*.8f,y-s*.8f,x+s*.8f,y+s*.8f,s*.2f,s*.2f,paint);c.drawLine(x-s*.45f,y-s*.35f,x+s*.45f,y-s*.35f,paint);c.drawLine(x-s*.45f,y,x+s*.45f,y,paint);c.drawLine(x-s*.45f,y+s*.35f,x+s*.45f,y+s*.35f,paint);break;
        }
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(count==0)return false;float cell=getWidth()/(float)count;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:downIndex=clamp((int)(e.getX()/cell));pressedIndex=downIndex;invalidate();return true;
            case MotionEvent.ACTION_MOVE:pressedIndex=clamp((int)(e.getX()/cell));invalidate();return true;
            case MotionEvent.ACTION_UP:int selected=clamp((int)(e.getX()/cell));boolean activate=selected==downIndex;pressedIndex=-1;downIndex=-1;invalidate();if(activate){performClick();AssistantService.performShortcut(actions[selected]);}return true;
            case MotionEvent.ACTION_CANCEL:pressedIndex=-1;downIndex=-1;invalidate();return true;
            default:return true;
        }
    }
    private int clamp(int v){return Math.max(0,Math.min(count-1,v));}
    @Override public boolean performClick(){super.performClick();return true;}
}
