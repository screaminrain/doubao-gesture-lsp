package work.doubao.gesture.runtime;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;

/** Small line icons. Use a 24-unit grid in both activities without host drawable lookups. */
public final class SettingsIcon extends Drawable {
    public enum Shape { NEXT, BACK, GO, KEYBOARD, TYPE, TUNE, BOX,
        REFRESH, CODE, CLOSE, INFO, POWER, CHECK, WARN }

    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int size;

    public SettingsIcon(Shape shape, int color, int px) {
        size = px;
        setBounds(0, 0, size, size);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(1.85f);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setColor(color);
        switch (shape) {
            case BACK: line(19,12, 5,12); line(12,5, 5,12, 12,19); break;
            case GO: line(4,12, 20,12); line(13,5, 20,12, 13,19); break;
            case NEXT: line(9,6, 15,12, 9,18); break;
            case CLOSE: line(6,6, 18,18); line(18,6, 6,18); break;
            case POWER:
                line(12, 3, 12, 11);
                path.addArc(3.5f, 4, 20.5f, 21, -56, 292); break;
            case INFO:
                path.addCircle(12,12,9, Path.Direction.CW);
                line(12,11, 12,16); line(12,7.5f, 12,7.6f); break;
            case CHECK:
                path.addCircle(12,12,9.5f, Path.Direction.CW);
                line(8,12.3f, 10.8f,15, 16.2f,9.5f); break;
            case WARN:
                path.addCircle(12,12,9.5f, Path.Direction.CW);
                line(12,7.2f, 12,12.6f); line(12,16.2f, 12.05f,16.2f); break;
            case KEYBOARD:
                box(1.5f,4.5f,22.5f,19.5f,3);
                for (int x=6; x<=18; x+=4) { line(x,9, x+0.05f,9); line(x,12, x+0.05f,12); }
                line(8,15.5f, 16,15.5f); break;
            case TYPE:
                line(2,7, 2,5, 15,5, 15,7); line(8.5f,5, 8.5f,19); line(5,19, 12,19);
                line(14,11, 22,11); line(18,11, 18,19); line(16,19, 20,19); break;
            case TUNE:
                line(3,7, 6,7); line(12,7, 21,7); path.addCircle(9,7,3,Path.Direction.CW);
                line(3,17, 12,17); line(18,17, 21,17); path.addCircle(15,17,3,Path.Direction.CW); break;
            case BOX:
                box(2.5f,3.5f,21.5f,8.5f,1.5f); line(4,9, 4,20, 20,20, 20,9);
                line(10,13, 14,13); break;
            case REFRESH:
                path.addArc(3.5f,3.5f,20.5f,20.5f,192,143); line(20,3, 20,9, 14,9);
                path.addArc(3.5f,3.5f,20.5f,20.5f,12,143); line(4,21, 4,15, 10,15); break;
            case CODE:
                line(7,7, 2,12, 7,17); line(17,7, 22,12, 17,17); line(14,4, 10,20); break;
        }
    }

    private void line(float... points) {
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
    }

    private void box(float x1, float y1, float x2, float y2, float radius) {
        path.addRoundRect(x1, y1, x2, y2, radius, radius, Path.Direction.CW);
    }

    @Override public void draw(Canvas canvas) {
        Rect rect = getBounds();
        canvas.save();
        canvas.translate(rect.left, rect.top);
        canvas.scale(rect.width() / 24f, rect.height() / 24f);
        canvas.drawPath(path, pen);
        canvas.restore();
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public void setAlpha(int alpha) { pen.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { pen.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    public static ImageView view(SettingsStyle ui, Shape shape, int color, int size) {
        ImageView v = new ImageView(ui.context);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setImageDrawable(new SettingsIcon(shape, color, ui.dp(size)));
        return v;
    }
}
