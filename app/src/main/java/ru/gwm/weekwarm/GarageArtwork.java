package ru.gwm.weekwarm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.animation.ValueAnimator;
import android.view.View;

final class GarageArtwork extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path body = new Path();
    private final Path glass = new Path();
    private final LinearGradient finish =
            new LinearGradient(0, 39, 0, 103, 0xff647b64, 0xff20292b, Shader.TileMode.CLAMP);
    private ValueAnimator lights;
    private float glow = 1;

    GarageArtwork(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        body.moveTo(20, 92);
        body.lineTo(24, 76);
        body.quadTo(30, 66, 52, 65);
        body.lineTo(95, 61);
        body.quadTo(123, 38, 144, 37);
        body.lineTo(233, 37);
        body.quadTo(263, 38, 282, 64);
        body.lineTo(305, 69);
        body.lineTo(320, 84);
        body.lineTo(320, 99);
        body.lineTo(20, 99);
        body.close();
        glass.moveTo(109, 61);
        glass.quadTo(129, 44, 149, 44);
        glass.lineTo(228, 44);
        glass.quadTo(252, 45, 271, 64);
        glass.lineTo(109, 64);
        glass.close();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lights = ValueAnimator.ofFloat(0.25f, 1f);
        lights.setDuration(650);
        lights.addUpdateListener(animation -> { glow = (float) animation.getAnimatedValue(); invalidate(); });
        lights.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (lights != null) lights.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = Math.min(getWidth() / 340f, getHeight() / 137f);
        canvas.save();
        canvas.translate((getWidth() - 340 * scale) / 2, (getHeight() - 137 * scale) / 2);
        canvas.scale(scale, scale);
        paint.setColor(0x72090d0b);
        canvas.drawOval(21, 107, 322, 128, paint);
        paint.setShader(finish);
        canvas.drawPath(body, paint);
        paint.setShader(null);
        paint.setColor(0xff141e20);
        canvas.drawPath(glass, paint);
        paint.setColor(0xff425748);
        paint.setStrokeWidth(2);
        canvas.drawLine(186, 44, 183, 64, paint);
        canvas.drawLine(99, 74, 274, 74, paint);
        drawWheel(canvas, 75);
        drawWheel(canvas, 268);
        paint.setColor(0xffbdf46d);
        paint.setAlpha(Math.round(225 * glow));
        canvas.drawRoundRect(27, 74, 51, 78, 3, 3, paint);
        paint.setColor(0xffff725e);
        canvas.drawRoundRect(300, 73, 313, 77, 2, 2, paint);
        canvas.restore();
    }

    private void drawWheel(Canvas canvas, int x) {
        paint.setColor(0xff0a0e10);
        canvas.drawCircle(x, 98, 21, paint);
        paint.setColor(0xff546460);
        canvas.drawCircle(x, 98, 12, paint);
        paint.setColor(0xff263231);
        canvas.drawCircle(x, 98, 7, paint);
    }
}
