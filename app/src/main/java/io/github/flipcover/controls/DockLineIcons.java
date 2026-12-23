package io.github.flipcover.controls;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Thin line variants used only in the dock. Other surfaces and app/tile icons are unchanged. */
final class DockLineIcons {
    private DockLineIcons() {}
    static Drawable icon(Context context, String id) {
        String path = switch (id) {
            case "back" -> "M19 12H5 M5 12L11 6 M5 12L11 18";
            case "home" -> "M3 11L12 4L21 11 M6 10V20H10V14H14V20H18V10";
            case "apps", "app_hub" -> "M4 4H9V9H4Z M15 4H20V9H15Z M4 15H9V20H4Z M15 15H20V20H15Z";
            case "recents", "system_recents" -> "M4 6H20V18H4Z M8 3H16 M8 21H16";
            case "controls" -> "M4 6H20 M4 12H20 M4 18H20 M8 4V8 M16 10V14 M10 16V20";
            default -> null;
        };
        if (path == null) return null;
        return new LineIcon(path, Ui.dp(context, 24));
    }
    // Only absolute M/L/H/V/Z commands are used by the dock glyphs above.
    private static Path parse(String data) {
        Path path = new Path();
        java.util.regex.Matcher tokens = java.util.regex.Pattern.compile("[MLHVZ]|-?[0-9]+").matcher(data);
        float x = 0, y = 0;
        while (tokens.find()) {
            String command = tokens.group();
            switch (command) {
                case "M", "L" -> {
                    tokens.find(); x = Float.parseFloat(tokens.group());
                    tokens.find(); y = Float.parseFloat(tokens.group());
                    if (command.equals("M")) path.moveTo(x, y); else path.lineTo(x, y);
                }
                case "H" -> { tokens.find(); x = Float.parseFloat(tokens.group()); path.lineTo(x, y); }
                case "V" -> { tokens.find(); y = Float.parseFloat(tokens.group()); path.lineTo(x, y); }
                case "Z" -> path.close();
                default -> throw new IllegalArgumentException("Invalid dock glyph");
            }
        }
        return path;
    }
    private static final class LineIcon extends Drawable {
        private final Path path;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;
        LineIcon(String data, int size) {
            path = parse(data);
            this.size = size;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.25f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(Ui.TEXT);
        }
        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            int save = canvas.save();
            canvas.translate(b.left, b.top);
            canvas.scale(b.width()/24f, b.height()/24f);
            paint.setStrokeWidth(1.25f * size / Math.max(1f, Math.min(b.width(), b.height())));
            canvas.drawPath(path, paint);
            canvas.restoreToCount(save);
        }
        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public int getAlpha() { return paint.getAlpha(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        @Override public void setTint(int color) { paint.setColor(color); invalidateSelf(); }
    }
}
