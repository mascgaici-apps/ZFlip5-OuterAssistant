package io.github.flipcover.controls;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** Aspect-preserving, user-positioned cover-display wallpaper crop. */
final class LauncherWallpaperDrawable extends Drawable {
    private final Bitmap bitmap;
    private final int solidColor;
    private int alpha;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Rect source = new Rect();
    private final RectF destination = new RectF();
    private final float zoom, horizontal, vertical;

    LauncherWallpaperDrawable(Bitmap bitmap, float zoom, float horizontal, float vertical) {
        this(bitmap, zoom, horizontal, vertical, 255);
    }

    LauncherWallpaperDrawable(Bitmap bitmap, float zoom, float horizontal, float vertical, int opacity) {
        if (bitmap == null || bitmap.isRecycled()) throw new IllegalArgumentException("壁纸图片不可用");
        this.bitmap = bitmap;
        this.solidColor = android.graphics.Color.TRANSPARENT;
        this.alpha = Math.max(0, Math.min(255, opacity));
        paint.setAlpha(this.alpha);
        this.zoom = Math.max(1f, Math.min(2.5f, zoom));
        this.horizontal = Math.max(0f, Math.min(1f, horizontal));
        this.vertical = Math.max(0f, Math.min(1f, vertical));
        source.set(0, 0, bitmap.getWidth(), bitmap.getHeight());
    }

    LauncherWallpaperDrawable(int solidColor, int opacity) {
        this.bitmap = null;
        this.solidColor = solidColor;
        this.alpha = Math.max(0, Math.min(255, opacity));
        this.zoom = 1f; this.horizontal = .5f; this.vertical = .5f;
        paint.setColor(solidColor);
        paint.setAlpha(this.alpha);
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty() || alpha == 0) return;
        if (bitmap != null && bitmap.isRecycled()) return;

        // Apply opacity to an isolated layer. This keeps bitmap pixels and solid-color
        // pixels fully opaque internally, then composites the complete wallpaper once.
        // It avoids paint-alpha interactions with bitmap formats and canvas state.
        int layer = canvas.saveLayerAlpha(bounds.left, bounds.top, bounds.right, bounds.bottom, alpha);
        if (bitmap == null) {
            paint.setColor(solidColor);
            paint.setAlpha(255);
            canvas.drawRect(bounds, paint);
        } else {
            // Cover the real available view bounds without ever changing the bitmap's aspect ratio.
            float scale = Math.max(bounds.width() / (float) bitmap.getWidth(), bounds.height() / (float) bitmap.getHeight()) * zoom;
            float width = bitmap.getWidth() * scale;
            float height = bitmap.getHeight() * scale;
            float left = bounds.left - Math.max(0f, width - bounds.width()) * horizontal;
            float top = bounds.top - Math.max(0f, height - bounds.height()) * vertical;
            destination.set(left, top, left + width, top + height);
            canvas.clipRect(bounds);
            paint.setAlpha(255);
            canvas.drawBitmap(bitmap, source, destination, paint);
        }
        canvas.restoreToCount(layer);
    }

    @Override public void setAlpha(int alpha) { this.alpha = Math.max(0, Math.min(255, alpha)); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return bitmap == null ? -1 : bitmap.getWidth(); }
    @Override public int getIntrinsicHeight() { return bitmap == null ? -1 : bitmap.getHeight(); }
}
