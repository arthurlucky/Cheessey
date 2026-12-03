package dev.xzyyysh.cheesseygui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.animation.LinearInterpolator;

import androidx.appcompat.widget.AppCompatTextView;

public final class ChessyMarqueeTextView extends AppCompatTextView {

    private ValueAnimator animator;
    private int measuredWidth;

    public ChessyMarqueeTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setSingleLine(true);
        setHorizontallyScrolling(true);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        measuredWidth = width;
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

    private void restart() {
        stop();
        CharSequence text = getText();
        if (TextUtils.isEmpty(text) || measuredWidth <= 0) {
            return;
        }
        int available = measuredWidth - getCompoundPaddingLeft() - getCompoundPaddingRight();
        int textWidth = (int) Math.ceil(getPaint().measureText(text.toString()));
        if (available <= 0 || textWidth <= available) {
            setScrollX(0);
            return;
        }
        int distance = textWidth - available;
        animator = ValueAnimator.ofInt(0, distance);
        animator.setDuration(Math.max(2200L, distance * 45L));
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> setScrollX((int) animation.getAnimatedValue()));
        animator.start();
    }

    private void stop() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }
}
