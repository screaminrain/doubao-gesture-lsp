package work.doubao.gesture;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;

/** Scalable keycap illustration. Layout reserves the space to the right of the title. */
final class SwipeBanner extends LinearLayout {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Path path = new Path();
    private final float density;
    private final LinearGradient edge, top, arrow;
    private final RadialGradient glow;

    public SwipeBanner(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        GradientDrawable blue = new GradientDrawable(GradientDrawable.Orientation.BL_TR,
                new int[]{0xff2249d8, 0xff3566fa, 0xff79bcff});
        blue.setCornerRadius(28 * density);
        setBackground(blue);
        setClipToOutline(true);
        setWillNotDraw(false);
        edge = new LinearGradient(-41,0,43,9,new int[]{0xffe5faff, 0xff9eceff,
                0xff77a9fe, 0xff5589ed, 0xff9dd6ff}, null, Shader.TileMode.CLAMP);
        top = new LinearGradient(-14,-43,30,39,new int[]{Color.WHITE, 0xfff7fcff,
                0xffd6e8ff}, null, Shader.TileMode.CLAMP);
        arrow = new LinearGradient(0,-24,0,25,0xff78ceff, 0xff2954ef, Shader.TileMode.CLAMP);
        glow = new RadialGradient(10,-16,108,0xa579d8ff,0x0076d9ff, Shader.TileMode.CLAMP);
    }

    private void solid(int color) {
        brush.setShader(null);
        brush.setStyle(Paint.Style.FILL);
        brush.setColor(color);
    }

    private void shine(Canvas c, float x, float y, float radius) {
        c.save();
        c.translate(x, y);
        c.scale(radius, radius);
        path.rewind();
        path.moveTo(0,-1); path.quadTo(.08f,-.1f,.87f,0);
        path.quadTo(.08f,.1f,0,1); path.quadTo(-.08f,.1f,-.87f,0);
        path.quadTo(-.08f,-.1f,0,-1);
        solid(0xebffffff);
        c.drawPath(path, brush);
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth() / density;
        float h = getChildAt(0).getHeight() / density;
        float scale = Math.min(1.14f, w / 350f);
        c.save();
        path.rewind();
        path.addRoundRect(0, 0, getWidth(), getHeight(), 28*density, 28*density, Path.Direction.CW);
        c.clipPath(path);
        c.scale(density, density);
        c.translate(w - 75 * scale, h / 2 + 3);
        c.scale(scale, scale);
        solid(Color.WHITE);
        brush.setShader(glow);
        c.drawCircle(10,-16,108,brush);
        c.rotate(-29);
        solid(0x62c8eeff);
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(1.1f);
        c.drawOval(-108,-32,142,33,brush);
        brush.setColor(0x3897f3ff);
        c.drawOval(-121,-42,152,41,brush);
        solid(0xffbcecff);
        c.drawCircle(-79,21,3,brush);
        c.rotate(29);
        shine(c, -57, -43, 9);
        shine(c, 49, 28, 6);
        shine(c, 25, -61, 4);
        solid(0xffccf7ff);
        c.drawCircle(-49, 52, 2, brush);
        c.drawCircle(51, -34, 2.3f, brush);
        c.rotate(-15);
        for (int i=7; i>0; i--) {
            solid(0x062031ca);
            c.drawRoundRect(-43-i, -19+i, 41+i, 57+i*1.7f, 23,23,brush);
        }
        solid(Color.WHITE);
        brush.setShader(edge);
        c.drawRoundRect(-44,-36,44,46,21,21,brush);
        brush.setShader(top);
        c.drawRoundRect(-43,-46,43,32,20,20,brush);
        solid(0xcaffffff);
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(1.5f);
        c.drawRoundRect(-42,-45,42,31,19,19,brush);
        brush.setShader(arrow);
        brush.setStrokeWidth(9);
        brush.setStrokeCap(Paint.Cap.ROUND);
        brush.setStrokeJoin(Paint.Join.ROUND);
        path.rewind();
        path.moveTo(0,-28); path.lineTo(0,12);
        path.moveTo(-18,-5); path.lineTo(0,13); path.lineTo(18,-5);
        c.drawPath(path,brush);
        c.restore();
    }
}
