package com.mascgaici.outerassistant;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import java.util.List;

public class NotchBarView extends View {
    private final Paint p = new Paint(3);
    private final int[] symbols = {0,1,2,3,4};
    private int barWidth, barHeight;
    private long downAt;
    private int downIndex = -1;

    public NotchBarView(Context c) {
        super(c);
        float d = getResources().getDisplayMetrics().density;
        barWidth = (int)(210*d); barHeight = (int)(42*d);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
        setClickable(true);
    }

    static Rect bestCutout(List<Rect> rects) {
        if (rects == null || rects.isEmpty()) return null;
        Rect best = null;
        for (Rect r : rects) if (best == null || r.width()*r.height() > best.width()*best.height()) best = new Rect(r);
        return best;
    }

    void placeAtCutout(Rect cutout, DisplayMetrics dm) {
        float density = dm.density;
        int w = Math.min((int)(300*density), Math.max((int)(150*density), cutout.width() + (int)(24*density)));
        int h = (int)(42*density);
        barWidth = w; barHeight = h;
        // Center the pill over the detected physical cutout; clamp to display bounds.
        int displayW = dm.widthPixels;
        int left = cutout.centerX() - w/2;
        left = Math.max(0, Math.min(displayW-w, left));
        WindowManager.LayoutParams lp = (WindowManager.LayoutParams)getLayoutParams();
        if (lp != null) {
            lp.width = w; lp.height = h; lp.x = left; lp.y = Math.max(0, cutout.centerY()-h/2);
            WindowManager wm = (WindowManager)getContext().getSystemService(Context.WINDOW_SERVICE);
            try { wm.updateViewLayout(this, lp); } catch (Exception ignored) { }
        }
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) { setMeasuredDimension(barWidth, barHeight); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        p.setColor(Color.BLACK); p.setStyle(Paint.Style.FILL);
        c.drawRoundRect(0,0,w,h,h/2,h/2,p);
        float cell = w/5f;
        for (int i=0;i<5;i++) drawIcon(c, cell*(i+.5f), h/2f, Math.min(h*.34f, cell*.22f), i);
    }

    private void drawIcon(Canvas c, float x, float y, float s, int index) {
        p.setColor(Color.WHITE); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(2f, s*.13f)); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        Path path = new Path();
        switch(index) {
            case 0: path.moveTo(x+s*.65f,y-s*.65f); path.lineTo(x-s*.15f,y); path.lineTo(x+s*.65f,y+s*.65f); path.moveTo(x-s*.1f,y); path.lineTo(x+s*.85f,y); break;
            case 1: c.drawRoundRect(x-s*.72f,y-s*.62f,x+s*.72f,y+s*.62f,s*.16f,s*.16f,p); c.drawLine(x-s*.38f,y-s*.24f,x+s*.38f,y-s*.24f,p); c.drawLine(x-s*.38f,y,x+s*.38f,y,p); c.drawLine(x-s*.38f,y+s*.24f,x+s*.18f,y+s*.24f,p); return;
            case 2: c.drawRoundRect(x-s*.72f,y-s*.58f,x+s*.52f,y+s*.58f,s*.15f,s*.15f,p); c.drawRoundRect(x-s*.42f,y-s*.82f,x+s*.78f,y+s*.34f,s*.15f,s*.15f,p); return;
            case 3: c.drawArc(x-s*.68f,y-s*.68f,x+s*.68f,y+s*.68f,-65,300,false,p); path.moveTo(x,y-s*.92f); path.lineTo(x+s*.35f,y-s*.62f); path.lineTo(x-s*.02f,y-s*.42f); break;
            default: path.moveTo(x-s*.75f,y); path.lineTo(x,y-s*.72f); path.lineTo(x+s*.75f,y); path.lineTo(x+s*.6f,y); path.lineTo(x+s*.6f,y+s*.65f); path.lineTo(x-s*.6f,y+s*.65f); path.lineTo(x-s*.6f,y); path.close(); break;
        }
        c.drawPath(path,p);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float cell = getWidth()/5f;
        if (e.getAction() == MotionEvent.ACTION_DOWN) { downIndex = Math.min(4, Math.max(0,(int)(e.getX()/cell))); downAt = android.os.SystemClock.uptimeMillis(); setPressed(true); return true; }
        if (e.getAction() == MotionEvent.ACTION_UP) { int up = Math.min(4, Math.max(0,(int)(e.getX()/cell))); setPressed(false); if (up == downIndex && android.os.SystemClock.uptimeMillis()-downAt < 800) performClick(); return true; }
        if (e.getAction() == MotionEvent.ACTION_CANCEL) { setPressed(false); return true; }
        return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
}
