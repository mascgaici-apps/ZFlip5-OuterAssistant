package com.mascgaici.outerassistant;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

public final class NotchBarView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int count;
    private final float preferredIconSize;
    private int pressedIndex = -1;
    private int downIndex = -1;

    public NotchBarView(Context context) {
        super(context);
        AssistantPrefs prefs = new AssistantPrefs(context);
        count = prefs.buttonCount();
        preferredIconSize = prefs.iconSizeDp() * getResources().getDisplayMetrics().density;
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
        setClickable(true);
        setFocusable(false);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        canvas.drawRoundRect(0, 0, w, h, h / 2f, h / 2f, paint);
        float cell = w / count;
        float size = Math.min(preferredIconSize, Math.min(h * .40f, cell * .30f));
        for (int i = 0; i < count; i++) {
            float cx = cell * (i + .5f), cy = h / 2f;
            if (i == pressedIndex) {
                paint.setColor(0x28FFFFFF);
                canvas.drawCircle(cx, cy, Math.min(cell, h) * .34f, paint);
            }
            drawIcon(canvas, cx, cy, size, i);
        }
    }

    private void drawIcon(Canvas canvas, float x, float y, float s, int index) {
        paint.setColor(Color.WHITE);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.8f, s * .105f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        Path p = new Path();
        switch (index) {
            case 0:
                p.moveTo(x + s * .65f, y - s * .7f); p.lineTo(x - s * .2f, y); p.lineTo(x + s * .65f, y + s * .7f);
                p.moveTo(x - s * .15f, y); p.lineTo(x + s * .8f, y); canvas.drawPath(p, paint); break;
            case 1:
                p.moveTo(x - s, y); p.lineTo(x, y - s * .85f); p.lineTo(x + s, y);
                p.moveTo(x - s * .68f, y - s * .2f); p.lineTo(x - s * .68f, y + s * .85f);
                p.lineTo(x + s * .68f, y + s * .85f); p.lineTo(x + s * .68f, y - s * .2f);
                canvas.drawPath(p, paint); break;
            case 2:
                canvas.drawRoundRect(x - s, y - s * .78f, x + s, y + s * .78f, s * .15f, s * .15f, paint);
                canvas.drawLine(x - s * .55f, y - s * .3f, x + s * .55f, y - s * .3f, paint);
                canvas.drawLine(x - s * .55f, y, x + s * .55f, y, paint);
                canvas.drawLine(x - s * .55f, y + s * .3f, x + s * .25f, y + s * .3f, paint); break;
            case 3:
                p.moveTo(x - s * .8f, y + s * .5f); p.lineTo(x - s * .55f, y + s * .2f);
                p.lineTo(x - s * .55f, y - s * .35f); p.quadTo(x, y - s * 1.2f, x + s * .55f, y - s * .35f);
                p.lineTo(x + s * .55f, y + s * .2f); p.lineTo(x + s * .8f, y + s * .5f); p.close();
                canvas.drawPath(p, paint); canvas.drawArc(x - s * .25f, y + s * .3f, x + s * .25f, y + s * .85f, 0, 180, false, paint); break;
            default:
                canvas.drawRoundRect(x - s * .8f, y - s * .8f, x + s * .8f, y + s * .8f, s * .2f, s * .2f, paint);
                canvas.drawLine(x - s * .45f, y - s * .35f, x + s * .45f, y - s * .35f, paint);
                canvas.drawLine(x - s * .45f, y, x + s * .45f, y, paint);
                canvas.drawLine(x - s * .45f, y + s * .35f, x + s * .45f, y + s * .35f, paint); break;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        float cell = getWidth() / (float)count;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downIndex = clamp((int)(event.getX() / cell));
                pressedIndex = downIndex; invalidate(); return true;
            case MotionEvent.ACTION_MOVE:
                pressedIndex = clamp((int)(event.getX() / cell)); invalidate(); return true;
            case MotionEvent.ACTION_UP:
                int selected = clamp((int)(event.getX() / cell));
                boolean activate = selected == downIndex;
                pressedIndex = -1; downIndex = -1; invalidate();
                if (activate) { performClick(); AssistantService.performShortcut(selected); }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressedIndex = -1; downIndex = -1; invalidate(); return true;
            default: return true;
        }
    }
    private int clamp(int value) { return Math.max(0, Math.min(count - 1, value)); }
    @Override public boolean performClick() { super.performClick(); return true; }
}
