package ru.gwm.weekwarm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class NavigationGlyph extends View {
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int page;

    NavigationGlyph(Context context, int page) {
        super(context);
        this.page = page;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.7f);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    void setInk(int color) {
        stroke.setColor(color);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        canvas.scale(getWidth() / 24f, getHeight() / 24f);
        if (page == 0) {
            car(canvas, stroke);
        } else if (page == 1) {
            canvas.drawCircle(12, 12, 8, stroke);
            canvas.drawLine(12, 7, 12, 12, stroke);
            canvas.drawLine(12, 12, 16, 14, stroke);
        } else if (page == 2) {
            canvas.drawCircle(12, 8, 3.2f, stroke);
            canvas.drawArc(5, 13, 19, 24, 180, 180, false, stroke);
        } else {
            for (int i = 0; i < 3; i++) {
                float y = 6 + i * 6;
                float knob = i == 1 ? 15 : 9;
                canvas.drawLine(3, y, knob - 2, y, stroke);
                canvas.drawCircle(knob, y, 2, stroke);
                canvas.drawLine(knob + 2, y, 21, y, stroke);
            }
        }
        canvas.restore();
    }

    static void car(Canvas canvas, Paint stroke) {
        Path outline = new Path();
        outline.moveTo(4, 13);
        outline.lineTo(7, 7);
        outline.lineTo(17, 7);
        outline.lineTo(20, 13);
        outline.lineTo(20, 18);
        outline.lineTo(4, 18);
        outline.close();
        canvas.drawPath(outline, stroke);
        canvas.drawLine(4, 13, 20, 13, stroke);
        canvas.drawLine(7, 18, 7, 20, stroke);
        canvas.drawLine(17, 18, 17, 20, stroke);
        canvas.drawLine(7, 15.5f, 9, 15.5f, stroke);
        canvas.drawLine(15, 15.5f, 17, 15.5f, stroke);
    }
}
