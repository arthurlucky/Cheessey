package dev.xzyyysh.cheesseygui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.animation.LinearInterpolator;

import androidx.appcompat.widget.AppCompatTextView;

public final class ChessyMarqueeTextView extends AppCompatTextView {

    private ValueAnimator animator;
    private int available;
    private int distance;
    private float offset;

    public ChessyMarqueeTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setSingleLine(true);
        setHorizontallyScrolling(true);
        setEllipsize(null);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        available = width - getCompoundPaddingLeft() - getCompoundPaddingRight();
        restart();
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        super.setText(text, type);
        post(this::restart);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        post(this::restart);
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        CharSequence text = getText();
        if (distance <= 0 || TextUtils.isEmpty(text)) {
            super.onDraw(canvas);
            return;
        }
        int save = canvas.save();
        canvas.translate(-offset, 0f);
        android.graphics.Paint paint = getPaint();
        paint.setColor(getCurrentTextColor());
        float x = getCompoundPaddingLeft();
        float y = (getHeight() - paint.ascent() - paint.descent()) * 0.5f;
        canvas.drawText(text, 0, text.length(), x, y, paint);
        canvas.restoreToCount(save);
    }

    private void restart() {
        stop();
        CharSequence text = getText();
        if (TextUtils.isEmpty(text) || getWidth() <= 0) {
            distance = 0;
            offset = 0f;
            invalidate();
            return;
        }
        available = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
        int textWidth = (int) Math.ceil(getPaint().measureText(text.toString()));
        distance = Math.max(0, textWidth - available);
        offset = 0f;
        if (distance <= 0) {
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(0f, distance);
        animator.setDuration(Math.max(2600L, distance * 55L));
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> {
            offset = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void stop() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }
}
