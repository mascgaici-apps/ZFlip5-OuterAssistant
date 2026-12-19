package io.github.flipcover.controls;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;

/** Thin, fixed-weight line glyphs used only by the cover dock. */
final class DockGlyphDrawable extends Drawable {
    private final Path path = new Path();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final float density;
    private int color = Color.WHITE;
    private int alpha = 255;

    private DockGlyphDrawable(float density, float strokeDp) {
        this.density = density;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(strokeDp * density);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    static Drawable create(android.content.Context context, String id) {
        float density = context.getResources().getDisplayMetrics().density;
        DockGlyphDrawable glyph = new DockGlyphDrawable(density, 1.65f);
        if (!glyph.build(id)) return null;
        return glyph;
    }

    private boolean build(String id) {
        switch (id) {
            case "app_dock" -> dock();
            case "app_hub" -> grid();
            case "controls", "system_controls" -> sliders();
            case "rotation" -> rotation();
            case "notifications", "notification_list" -> bell();
            default -> { return false; }
        }
        return true;
    }

    private void dock() {
        roundRect(3.0f, 4.0f, 21.0f, 20.0f, 3.0f);
        line(3.5f, 14.5f, 20.5f, 14.5f);
        circle(8.0f, 9.5f, 0.7f); circle(12.0f, 9.5f, 0.7f); circle(16.0f, 9.5f, 0.7f);
    }

    private void grid() {
        float[] xs = {4f, 10f, 16f};
        float[] ys = {4f, 10f, 16f};
        for (float y : ys) for (float x : xs) roundRect(x, y, x + 4f, y + 4f, .8f);
    }

    private void sliders() {
        line(3f, 6f, 21f, 6f); line(3f, 12f, 21f, 12f); line(3f, 18f, 21f, 18f);
        circle(8f, 6f, 2f); circle(15f, 12f, 2f); circle(10f, 18f, 2f);
    }

    private void rotation() {
        roundRect(7.0f, 5.0f, 17.0f, 19.0f, 2.0f);
        line(10f, 8f, 14f, 8f); line(10f, 16f, 14f, 16f);
        path.moveTo(5.0f, 9.0f); path.cubicTo(5.8f, 5.2f, 9.0f, 2.8f, 12.8f, 3.0f);
        path.moveTo(10.8f, 1.5f); path.lineTo(13.2f, 3.0f); path.lineTo(11.0f, 5.0f);
        path.moveTo(19.0f, 15.0f); path.cubicTo(18.2f, 18.8f, 15.0f, 21.2f, 11.2f, 21.0f);
        path.moveTo(13.2f, 19.0f); path.lineTo(10.8f, 21.0f); path.lineTo(13.0f, 22.5f);
    }

    private void bell() {
        path.moveTo(5f, 17.5f); path.lineTo(7f, 15f); path.lineTo(7f, 10.5f);
        path.cubicTo(7f, 7.4f, 9.1f, 5f, 12f, 5f); path.cubicTo(14.9f, 5f, 17f, 7.4f, 17f, 10.5f);
        path.lineTo(17f, 15f); path.lineTo(19f, 17.5f); path.close();
        path.moveTo(9f, 20f); path.quadTo(12f, 22f, 15f, 20f);
        line(11f, 3f, 13f, 3f);
    }

    private void line(float x1, float y1, float x2, float y2) {
        path.moveTo(x1, y1); path.lineTo(x2, y2);
    }
    private void circle(float x, float y, float radius) {
        path.addCircle(x, y, radius, Path.Direction.CW);
    }
    private void roundRect(float left, float top, float right, float bottom, float radius) {
        path.addRoundRect(new RectF(left, top, right, bottom), radius, radius, Path.Direction.CW);
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        matrix.setScale(bounds.width() / 24f, bounds.height() / 24f);
        matrix.postTranslate(bounds.left, bounds.top);
        Path transformed = new Path();
        path.transform(matrix, transformed);
        paint.setColor(color);
        paint.setAlpha(alpha);
        paint.setColorFilter(color == Color.WHITE ? null : new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        canvas.drawPath(transformed, paint);
    }

    @Override public void setTint(int tintColor) { color = tintColor; invalidateSelf(); }
    @Override public void setAlpha(int value) { alpha = value; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return Math.round(24f * density); }
    @Override public int getIntrinsicHeight() { return Math.round(24f * density); }
}
