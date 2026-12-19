package io.github.flipcover.controls;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** Direct-manipulation wallpaper crop editor: drag with one finger, pinch with two. */
final class LauncherWallpaperEditorView extends View {
    private final Prefs prefs;
    private Bitmap bitmap;
    private int solidColor = android.graphics.Color.TRANSPARENT;
    private int opacity;
    private String bitmapError;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private float zoom, horizontal, vertical, lastX, lastY;
    private boolean pinching;
    private final ScaleGestureDetector scaleDetector;
    LauncherWallpaperEditorView(Context context, Prefs prefs) {
        super(context); this.prefs = prefs;
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector detector) { return bitmap != null && !bitmap.isRecycled(); }
            @Override public boolean onScale(ScaleGestureDetector detector) {
                if (bitmap == null || bitmap.isRecycled() || getWidth() <= 0 || getHeight() <= 0) return false;
                float oldScale = Math.max(getWidth() / (float) bitmap.getWidth(), getHeight() / (float) bitmap.getHeight()) * zoom;
                float nextZoom = Math.max(1f, Math.min(2.5f, zoom * detector.getScaleFactor()));
                if (Math.abs(nextZoom - zoom) < .0001f) return true;
                float focusX = detector.getFocusX(), focusY = detector.getFocusY();
                float imageX = (focusX + Math.max(0f, bitmap.getWidth() * oldScale - getWidth()) * horizontal) / oldScale;
                float imageY = (focusY + Math.max(0f, bitmap.getHeight() * oldScale - getHeight()) * vertical) / oldScale;
                zoom = nextZoom;
                float nextScale = Math.max(getWidth() / (float) bitmap.getWidth(), getHeight() / (float) bitmap.getHeight()) * zoom;
                float overflowX = Math.max(0f, bitmap.getWidth() * nextScale - getWidth());
                float overflowY = Math.max(0f, bitmap.getHeight() * nextScale - getHeight());
                if (overflowX > 0) horizontal = Math.max(0f, Math.min(1f, (imageX * nextScale - focusX) / overflowX));
                if (overflowY > 0) vertical = Math.max(0f, Math.min(1f, (imageY * nextScale - focusY) / overflowY));
                invalidate();
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector detector) { save(); }
        });
        zoom = Math.max(1f, Math.min(2.5f, prefs.data.getInt("launcher_wallpaper_zoom", 100) / 100f));
        horizontal = Math.max(0f, Math.min(1f, prefs.data.getInt("launcher_wallpaper_x", 50) / 100f));
        vertical = Math.max(0f, Math.min(1f, prefs.data.getInt("launcher_wallpaper_y", 50) / 100f));
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setClickable(true);
        opacity = Math.max(0, Math.min(100, prefs.data.getInt("launcher_wallpaper_opacity", 100))) * 255 / 100;
        String value = prefs.launcherWallpaperUri();
        if (value.startsWith("coveros:color:")) {
            try { solidColor = Color.parseColor("#" + value.substring("coveros:color:".length())); } catch (IllegalArgumentException ignored) { solidColor = android.graphics.Color.TRANSPARENT; }
        } else if (value.startsWith("coveros:")) {
            try { bitmap = builtInWallpaper(value.substring("coveros:".length())); } catch (RuntimeException ignored) { bitmap = null; }
        } else if (!value.isEmpty()) try {
            Uri uri = Uri.parse(value);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (java.io.InputStream stream = context.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(stream, null, bounds);
            }
            int largest = Math.max(bounds.outWidth, bounds.outHeight);
            if (largest <= 0) throw new java.io.IOException("无法读取图片尺寸");
            int sample = 1;
            while (largest / sample > 2048) sample *= 2;
            BitmapFactory.Options decode = new BitmapFactory.Options();
            decode.inSampleSize = sample;
            decode.inPreferredConfig = Bitmap.Config.RGB_565;
            try (java.io.InputStream stream = context.getContentResolver().openInputStream(uri)) {
                bitmap = BitmapFactory.decodeStream(stream, null, decode);
            }
            if (bitmap == null) throw new java.io.IOException("无法解码壁纸图片");
        } catch (Exception error) { bitmap = null; bitmapError = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(); }
        setContentDescription("壁纸预览；单指拖动图片，双指捏合缩放");
    }
    void resetPosition() { zoom = 1f; horizontal = vertical = .5f; save(); invalidate(); }
    void opacity(int percent) { opacity = Math.max(0, Math.min(100, percent)) * 255 / 100; invalidate(); }
    private Bitmap builtInWallpaper(String preset) {
        int[] colors = switch (preset) {
            case "aurora" -> new int[]{0xFF071B36, 0xFF075B70, 0xFF19A68F, 0xFF10233F};
            case "violet" -> new int[]{0xFF160D35, 0xFF542B78, 0xFF9A4D86, 0xFF24143F};
            case "sunset" -> new int[]{0xFF35152D, 0xFF9B3E4A, 0xFFE9824A, 0xFF3A203B};
            default -> throw new IllegalArgumentException("未知的内置壁纸");
        };
        Bitmap result = Bitmap.createBitmap(1080, 1440, Bitmap.Config.RGB_565);
        Canvas canvas = new Canvas(result); Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(0, 0, 1080, 1440, colors, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, 1080, 1440, fill); fill.setShader(null);
        fill.setColor(0x44FFFFFF); canvas.drawCircle(820, 340, 260, fill);
        fill.setColor(0x2200D9FF); canvas.drawCircle(180, 1050, 420, fill);
        fill.setColor(0x18FFFFFF); canvas.drawCircle(540, 760, 300, fill);
        return result;
    }
    private void save() {
        prefs.data.edit().putInt("launcher_wallpaper_zoom", Math.round(zoom * 100))
            .putInt("launcher_wallpaper_x", Math.round(horizontal * 100))
            .putInt("launcher_wallpaper_y", Math.round(vertical * 100)).apply();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(0xff151922);
        if (solidColor != android.graphics.Color.TRANSPARENT) {
            paint.setColor(solidColor); paint.setAlpha(opacity);
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
            paint.setAlpha(255);
            drawHint(canvas, "纯色背景 · 可调整透明度");
            return;
        }
        if (bitmap == null || bitmap.isRecycled()) {
            paint.setColor(0xffc5ccd6); paint.setTextSize(14*getResources().getDisplayMetrics().density);
            String message = bitmapError == null ? "先选择一张相册图片" : "图片读取失败：" + bitmapError;
            canvas.drawText(message, 18*getResources().getDisplayMetrics().density, getHeight()/2f, paint);
            return;
        }
        float scale=Math.max(getWidth()/(float)bitmap.getWidth(),getHeight()/(float)bitmap.getHeight())*zoom;
        float w=bitmap.getWidth()*scale,h=bitmap.getHeight()*scale;
        float left=-(Math.max(0,w-getWidth())*horizontal),top=-(Math.max(0,h-getHeight())*vertical);
        canvas.save(); canvas.clipRect(0,0,getWidth(),getHeight());
        paint.setAlpha(opacity); canvas.drawBitmap(bitmap,null,new RectF(left,top,left+w,top+h),paint); paint.setAlpha(255); canvas.restore();
        drawHint(canvas, "拖动调整位置 · 双指缩放");
    }
    private void drawHint(Canvas canvas, String message) {
        float density = getResources().getDisplayMetrics().density;
        float height = 30 * density;
        paint.setAlpha(255);
        paint.setColor(0x99000000);
        canvas.drawRect(0, Math.max(0, getHeight() - height), getWidth(), getHeight(), paint);
        paint.setColor(0xfff5f7fa);
        paint.setTextSize(11 * density);
        canvas.drawText(message, 12 * density, getHeight() - 10 * density, paint);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        // Keep the complete pointer stream in this editor; the parent settings scroller
        // must not turn a two-finger scale gesture into a vertical scroll.
        scaleDetector.onTouchEvent(e);
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                lastX=e.getX(); lastY=e.getY(); pinching=false; return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN -> {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                pinching=true;
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (scaleDetector.isInProgress() || e.getPointerCount() > 1) {
                    pinching=true; invalidate(); return true;
                }
                if(bitmap==null || pinching) return true;
                float scale=Math.max(getWidth()/(float)bitmap.getWidth(),getHeight()/(float)bitmap.getHeight())*zoom;
                float overflowX=Math.max(1f,bitmap.getWidth()*scale-getWidth());
                float overflowY=Math.max(1f,bitmap.getHeight()*scale-getHeight());
                horizontal=Math.max(0f,Math.min(1f,horizontal-(e.getX()-lastX)/overflowX));
                vertical=Math.max(0f,Math.min(1f,vertical-(e.getY()-lastY)/overflowY));
                lastX=e.getX();lastY=e.getY();invalidate();return true;
            }
            case MotionEvent.ACTION_POINTER_UP -> {
                if (e.getPointerCount() > 1) {
                    int remaining = e.getActionIndex() == 0 ? 1 : 0;
                    lastX=e.getX(remaining); lastY=e.getY(remaining);
                }
                pinching=false; save(); return true;
            }
            case MotionEvent.ACTION_UP -> {
                save(); pinching=false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                performClick(); return true;
            }
            case MotionEvent.ACTION_CANCEL -> {
                save(); pinching=false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}