package dev.xzyyysh.cheesseygui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

public final class ChessyResizeGrip extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ChessyResizeGrip(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(1.4f));
        paint.setColor(0xFF8C8C8C);
    }

    public void setColor(int color) {
        paint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        float inset = dp(3f);
        float gap = dp(4f);
        for (int index = 0; index < 3; index++) {
            float offset = inset + index * gap;
            if (offset >= width || offset >= height) {
                return;
            }
            canvas.drawLine(width - inset, height - offset, width - offset, height - inset, paint);
        }
    }

    private float dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
