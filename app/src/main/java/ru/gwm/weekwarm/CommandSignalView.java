package ru.gwm.weekwarm;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.LinearInterpolator;

final class CommandSignalView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ValueAnimator signal = ValueAnimator.ofFloat(0f, 1f);
    private float progress = .5f;

    CommandSignalView(Context context, int color) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        signal.setDuration(1250);
        signal.setRepeatCount(ValueAnimator.INFINITE);
        signal.setInterpolator(new LinearInterpolator());
        signal.addUpdateListener(animation -> {
            progress = (float) animation.getAnimatedValue();
            invalidate();
        });
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()) signal.start();
    }

    @Override protected void onDetachedFromWindow() {
        signal.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = Math.min(getWidth() / 240f, getHeight() / 84f);
        canvas.save();
        canvas.translate((getWidth() - 240 * scale) / 2f, (getHeight() - 84 * scale) / 2f);
        canvas.scale(scale, scale);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        paint.setAlpha(220);
        canvas.drawRoundRect(26, 22, 53, 63, 5, 5, paint);
        canvas.drawLine(36, 57, 43, 57, paint);
        canvas.save();
        canvas.translate(174, 27);
        canvas.scale(1.24f, 1.24f);
        NavigationGlyph.car(canvas, paint);
        canvas.restore();

        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 8; i++) {
            float position = i / 7f;
            float distance = Math.abs(position - progress);
            float strength = Math.max(0, 1f - 3.5f * distance);
            paint.setAlpha((int) (50 + 205 * strength));
            canvas.drawCircle(68 + position * 95, 43, 1.7f + strength * 2.4f, paint);
        }
        canvas.restore();
    }
}
