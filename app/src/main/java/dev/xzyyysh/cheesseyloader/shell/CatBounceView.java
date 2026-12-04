package dev.xzyyysh.cheesseyloader.shell;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import dev.xzyyysh.cheesseyloader.R;

public final class CatBounceView extends View {

    private static final float PERIOD_MS = 1800f;
    private static final float START_OFFSET_MS = 133f;
    private static final float SLOT_RATIO = 298f / 400f;
    private static final float PUFF_MIRROR = 396f;

    private static final int EASE_IN = 1;
    private static final int EASE_OUT = 2;
    private static final int EASE_IN_OUT = 3;

    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint carvePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint padPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint puffPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    private long started;

    public CatBounceView(Context context) {
        this(context, null);
    }

    public CatBounceView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        bodyPaint.setStyle(Paint.Style.FILL);
        bodyPaint.setColor(ContextCompat.getColor(context, R.color.loader_text));
        carvePaint.setStyle(Paint.Style.FILL);
        carvePaint.setColor(ContextCompat.getColor(context, R.color.loader_window));
        padPaint.setStyle(Paint.Style.FILL);
        padPaint.setColor(ContextCompat.getColor(context, R.color.loader_muted));
        puffPaint.setStyle(Paint.Style.FILL);
        puffPaint.setColor(ContextCompat.getColor(context, R.color.loader_muted));
    }

    private static final float[] CAT_Y_STOPS = {
            0, 29.63f, 38.889f, 42.593f, 48.148f, 51.852f, 55.556f, 57.407f, 59.259f, 61.111f, 62.963f,
            64.815f, 66.667f, 68.519f, 70.37f, 72.222f, 74.074f, 75.926f, 77.778f, 79.63f, 81.481f,
            83.333f, 85.185f, 87.037f, 88.889f, 90.741f, 92.593f, 94.444f, 96.296f, 98.148f, 100
    };

    private static final float[] CAT_Y_VALUES = {
            -151, 31, 41, 41, 31, 27, 27, -1, -23, -38, -51, -62, -72, -80, -88, -96, -102, -109, -114,
            -120, -125, -129, -133, -137, -140, -143, -145, -147, -149, -150, -151
    };

    private static final float[] SQUASH_STOPS = {
            0, 22.222f, 27.778f, 29.63f, 38.889f, 42.593f, 48.148f, 51.852f, 55.556f, 57.407f, 62.963f,
            72.222f, 100
    };

    private static final float[] SQUASH_X = {
            1, 1, 0.96f, 1.02f, 1.15f, 1.14f, 1.05f, 1, 1.03f, 0.96f, 0.96f, 1, 1
    };

    private static final float[] SQUASH_Y = {
            1, 1, 1.05f, 0.97f, 0.9f, 0.9f, 0.97f, 1, 0.97f, 1.04f, 1.05f, 1, 1
    };
    private static final int[] CAT_Y_EASES = {
            EASE_IN, EASE_OUT, 0, EASE_IN_OUT, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };

    private static final int[] SQUASH_EASES = {
            0, 0, 0, EASE_OUT, 0, EASE_IN_OUT, 0, 0, 0, 0, EASE_IN_OUT, 0, 0
    };

    private static final float[] PAD_STOPS = {
            0, 25.926f, 27.778f, 29.63f, 31.481f, 33.333f, 35.185f, 37.037f, 38.889f, 40.741f, 42.593f,
            44.444f, 46.296f, 48.148f, 50, 51.852f, 53.704f, 55.556f, 57.407f, 59.259f, 61.111f, 62.963f,
            64.815f, 66.667f, 68.519f, 70.37f, 72.222f, 74.074f, 75.926f, 77.778f, 79.63f, 81.481f,
            83.333f, 85.185f, 87.037f, 88.889f, 100
    };

    private static final float[] PAD_WIDTH = {
            279, 279, 287, 295, 307, 319, 331, 342, 349, 355, 357, 355, 349, 337, 319, 307, 271, 246,
            227, 211, 203, 199, 203, 215, 236, 263, 286, 303, 310, 309, 307, 301, 293, 287, 281, 279,
            279
    };

    private static final float[] PAD_HEIGHT = {
            13, 13, 18, 32, 35, 38, 41, 46, 51, 51, 51, 51, 51, 49, 44, 42, 32, 26, 20, 17, 14, 13, 13,
            13, 13, 13, 13, 13, 13, 13, 13, 13, 13, 13, 13, 13, 13
    };

    private static final float[] PAD_OPACITY_STOPS = {
            0, 25.926f, 27.778f, 29.63f, 38.889f, 51.852f, 53.704f, 61.111f, 72.222f, 100
    };

    private static final float[] PAD_OPACITY = {
            0.73f, 0.73f, 0.66f, 0.5f, 0.47f, 0.5f, 0.56f, 0.62f, 0.73f, 0.73f
    };
    private static final float[] PUFF_BIG_STOPS = {
            0, 58.333f, 59.259f, 61.111f, 62.963f, 64.815f, 66.667f, 68.519f, 70.37f, 72.222f, 74.074f,
            77.778f, 79.63f, 81.481f, 83.333f, 85.185f, 87.037f, 88.889f, 100
    };

    private static final float[] PUFF_BIG_X = {
            176, 176, 177, 170, 155, 105, 90, 82, 78, 75, 72, 68, 66, 64, 63, 63, 63, 63, 63
    };

    private static final float[] PUFF_BIG_Y = {
            226, 226, 228, 218, 208, 166, 152, 147, 142, 140, 137, 134, 132, 130, 128, 128, 128, 128,
            128
    };

    private static final float[] PUFF_BIG_SCALE = {
            0, 0, 0.6f, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0.77f, 0.55f, 0.23f, 0.11f, 0, 0
    };

    private static final float[] PUFF_SMALL_STOPS = {
            0, 58.333f, 59.259f, 64.815f, 66.667f, 68.519f, 70.37f, 72.222f, 74.074f, 75.926f, 77.778f,
            79.63f, 81.481f, 83.333f, 85.185f, 87.037f, 88.889f, 92.593f, 100
    };

    private static final float[] PUFF_SMALL_X = {
            188, 188, 188, 178, 160, 141, 136, 132, 130, 128, 127, 125, 125, 124, 123, 123, 123, 123,
            123
    };

    private static final float[] PUFF_SMALL_Y = {
            240, 240, 240, 233, 227, 218, 216, 214, 213, 212, 211, 211, 211, 210, 210, 209, 209, 209,
            209
    };

    private static final float[] PUFF_SMALL_SCALE = {
            0, 0, 0.7f, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0.95f, 0.85f, 0.7f, 0.45f, 0.2f, 0, 0
    };
    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = resolveSize(getSuggestedMinimumWidth(), widthMeasureSpec);
        if (width <= 0) {
            width = Math.round(getResources().getDisplayMetrics().density * 96f);
        }
        setMeasuredDimension(width, Math.round(width * SLOT_RATIO));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        started = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float unit = getWidth() / 400f;
        float time = progress();
        drawPad(canvas, time, unit);
        drawPuff(canvas, time, unit, true, false);
        drawPuff(canvas, time, unit, true, true);
        drawPuff(canvas, time, unit, false, false);
        drawPuff(canvas, time, unit, false, true);
        drawCat(canvas, time, unit);
        if (isShown()) {
            postInvalidateOnAnimation();
        }
    }

    private float progress() {
        long elapsed = SystemClock.uptimeMillis() - started + (long) START_OFFSET_MS;
        return (elapsed % (long) PERIOD_MS) / PERIOD_MS;
    }

    private void drawPad(Canvas canvas, float time, float unit) {
        float width = sample(PAD_STOPS, PAD_WIDTH, null, time) * unit;
        float height = sample(PAD_STOPS, PAD_HEIGHT, null, time) * unit;
        float opacity = sample(PAD_OPACITY_STOPS, PAD_OPACITY, null, time);
        float left = 198f * unit - width / 2f;
        float top = 243f * unit;
        float radius = 7f * unit;
        padPaint.setAlpha(Math.round(255f * 0.4f * opacity));
        path.reset();
        path.moveTo(left + radius, top);
        path.lineTo(left + width - radius, top);
        path.quadTo(left + width, top, left + width, top + radius);
        path.cubicTo(left + width, top + height, left, top + height, left, top + radius);
        path.quadTo(left, top, left + radius, top);
        path.close();
        canvas.drawPath(path, padPaint);
    }

    private void drawPuff(Canvas canvas, float time, float unit, boolean big, boolean mirror) {
        float[] stops = big ? PUFF_BIG_STOPS : PUFF_SMALL_STOPS;
        float[] xs = big ? PUFF_BIG_X : PUFF_SMALL_X;
        float[] ys = big ? PUFF_BIG_Y : PUFF_SMALL_Y;
        float[] scales = big ? PUFF_BIG_SCALE : PUFF_SMALL_SCALE;
        float scale = sample(stops, scales, null, time);
        if (scale <= 0.01f) {
            return;
        }
        float x = sample(stops, xs, null, time);
        if (mirror) {
            x = PUFF_MIRROR - x;
        }
        float y = sample(stops, ys, null, time);
        puffPaint.setAlpha(Math.round(255f * 0.22f));
        canvas.drawCircle(x * unit, y * unit, 22f * unit * scale, puffPaint);
    }

    private void drawCat(Canvas canvas, float time, float unit) {
        float offsetY = sample(CAT_Y_STOPS, CAT_Y_VALUES, CAT_Y_EASES, time) * unit;
        float scaleX = sample(SQUASH_STOPS, SQUASH_X, SQUASH_EASES, time);
        float scaleY = sample(SQUASH_STOPS, SQUASH_Y, SQUASH_EASES, time);

        canvas.save();
        canvas.translate(124f * unit, 141f * unit + offsetY);
        canvas.scale(scaleX, scaleY, 64f * unit, 102f * unit);

        carvePaint.setStyle(Paint.Style.STROKE);
        carvePaint.setStrokeWidth(6f * unit);
        carvePaint.setStrokeJoin(Paint.Join.ROUND);
        path.reset();
        path.moveTo(23f * unit, 38f * unit);
        path.lineTo(29f * unit, 4f * unit);
        path.lineTo(52f * unit, 22f * unit);
        path.close();
        path.moveTo(76f * unit, 22f * unit);
        path.lineTo(99f * unit, 4f * unit);
        path.lineTo(105f * unit, 38f * unit);
        path.close();
        canvas.drawPath(path, carvePaint);

        bodyPaint.setStyle(Paint.Style.STROKE);
        bodyPaint.setStrokeWidth(7f * unit);
        bodyPaint.setStrokeCap(Paint.Cap.ROUND);
        path.reset();
        path.moveTo(106f * unit, 96f * unit);
        path.cubicTo(121f * unit, 101f * unit, 134f * unit, 100f * unit, 143f * unit, 87f * unit);
        canvas.drawPath(path, bodyPaint);

        bodyPaint.setStyle(Paint.Style.FILL);
        path.reset();
        path.moveTo(64f * unit, 18f * unit);
        path.cubicTo(101f * unit, 18f * unit, 124f * unit, 44f * unit, 124f * unit, 71f * unit);
        path.cubicTo(124f * unit, 93f * unit, 99f * unit, 102f * unit, 64f * unit, 102f * unit);
        path.cubicTo(29f * unit, 102f * unit, 4f * unit, 93f * unit, 4f * unit, 71f * unit);
        path.cubicTo(4f * unit, 44f * unit, 27f * unit, 18f * unit, 64f * unit, 18f * unit);
        path.close();
        canvas.drawPath(path, bodyPaint);

        carvePaint.setStyle(Paint.Style.FILL);
        float eyeRadius = 5.5f * unit;
        rect.set(39.5f * unit, 38f * unit, 50.5f * unit, 58f * unit);
        canvas.drawRoundRect(rect, eyeRadius, eyeRadius, carvePaint);
        rect.set(70.5f * unit, 38f * unit, 81.5f * unit, 58f * unit);
        canvas.drawRoundRect(rect, eyeRadius, eyeRadius, carvePaint);

        canvas.restore();
    }

    private static float sample(float[] stops, float[] values, int[] eases, float time) {
        float progress = Math.min(100f, Math.max(0f, time * 100f));
        if (progress <= stops[0]) {
            return values[0];
        }
        if (progress >= stops[stops.length - 1]) {
            return values[values.length - 1];
        }
        int index = 0;
        while (index < stops.length - 2 && progress > stops[index + 1]) {
            index++;
        }
        float span = stops[index + 1] - stops[index];
        float local = span <= 0f ? 1f : (progress - stops[index]) / span;
        if (eases != null) {
            switch (eases[index]) {
                case EASE_IN:
                    local = bezier(0.32f, 0f, 0.67f, 0f, local);
                    break;
                case EASE_OUT:
                    local = bezier(0.5f, 1f, 0.89f, 1f, local);
                    break;
                case EASE_IN_OUT:
                    local = bezier(0.37f, 0f, 0.63f, 1f, local);
                    break;
                default:
                    break;
            }
        }
        return values[index] + (values[index + 1] - values[index]) * local;
    }

    private static float bezier(float x1, float y1, float x2, float y2, float x) {
        if (x <= 0f) {
            return 0f;
        }
        if (x >= 1f) {
            return 1f;
        }
        float guess = x;
        for (int step = 0; step < 8; step++) {
            float one = 1f - guess;
            float point = 3f * guess * one * one * x1 + 3f * guess * guess * one * x2 + guess * guess * guess;
            float slope = 3f * one * one * x1 + 6f * guess * one * (x2 - x1) + 3f * guess * guess * (1f - x2);
            if (Math.abs(slope) < 1e-6f) {
                break;
            }
            guess -= (point - x) / slope;
            guess = Math.min(1f, Math.max(0f, guess));
        }
        float one = 1f - guess;
        return 3f * guess * one * one * y1 + 3f * guess * guess * one * y2 + guess * guess * guess;
    }
}
