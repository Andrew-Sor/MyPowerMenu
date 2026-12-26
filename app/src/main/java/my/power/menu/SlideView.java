package my.power.menu;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/** Горизонтальный слайдер в стиле iOS. */
final class SlideView extends View {

    interface Listener {
        void onProgress(SlideView view, float progress);
        void onComplete(SlideView view);
    }

    private static final float THRESHOLD = 0.95f;

    private static final int[] TRACK_COLORS = {
            0xFFA6CDE8, 0xFFB5D2A8, 0xFFE8D3A0, 0xFFF8D8B8, 0xFFF3DCD6, 0xFFEFE2DA};
    private static final float[] TRACK_STOPS = {0f, 0.25f, 0.42f, 0.56f, 0.76f, 1f};

    private final String text;
    private final Drawable icon;
    private final Listener listener;

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gray = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallback = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix matrix = new Matrix();

    private LinearGradient shimmer;
    private ValueAnimator shimmerAnimator;
    private ValueAnimator returnAnimator;
    private float shimmerPhase;
    private float progress;
    private float dragOffset;
    private boolean dragging;
    private boolean completed;

    SlideView(Context context, String text, Drawable icon, Listener listener) {
        super(context);
        this.text = text;
        this.icon = icon;
        this.listener = listener;
        setContentDescription(text);
        knob.setColor(0xFFFFFFFF);
        fallback.setColor(0xFFF03A17);
        fallback.setStyle(Paint.Style.STROKE);
        fallback.setStrokeCap(Paint.Cap.ROUND);
    }

    private float margin() {
        return getHeight() * 0.066f;
    }

    private float travel() {
        return getWidth() - getHeight();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        track.setShader(new LinearGradient(0, 0, w, 0,
                TRACK_COLORS, TRACK_STOPS, Shader.TileMode.CLAMP));

        float room = w - h - h * 0.45f;
        label.setTextSize(h * 0.26f);
        float width = label.measureText(text);
        if (width > room) label.setTextSize(label.getTextSize() * room / width);

        float band = w * 0.18f;
        shimmer = new LinearGradient(-band, 0, band, 0,
                new int[]{0xB3000000, 0xFFFFFFFF, 0xB3000000}, null, Shader.TileMode.CLAMP);
        label.setShader(shimmer);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float left = progress * travel();

        // дорожка начинается там, где сейчас кнопка
        rect.set(left, 0, w, h);
        track.setAlpha(Math.round(235 * Math.max(0, 1 - progress * 2)));
        canvas.drawRoundRect(rect, h / 2, h / 2, track);
        gray.setColor(0xFFFFFFFF);
        gray.setAlpha(Math.round(Math.min(1, progress * 2) * (110 - 60 * progress)));
        canvas.drawRoundRect(rect, h / 2, h / 2, gray);

        float textAlpha = Math.max(0, 1 - progress * 5);
        if (textAlpha > 0) {
            // блик проходит по тексту, потом пауза
            matrix.setTranslate(h * 0.5f + shimmerPhase * w * 1.6f, 0);
            shimmer.setLocalMatrix(matrix);
            label.setAlpha(Math.round(255 * textAlpha));
            float x = h + (w - h - h * 0.3f - label.measureText(text)) / 2;
            float y = h / 2 - (label.ascent() + label.descent()) / 2;
            canvas.drawText(text, x, y, label);
        }

        float cx = left + h / 2;
        float cy = h / 2;
        canvas.drawCircle(cx, cy, h / 2 - margin(), knob);

        int half = Math.round(h * 0.21f);
        if (icon != null) {
            icon.setBounds(Math.round(cx) - half, Math.round(cy) - half,
                    Math.round(cx) + half, Math.round(cy) + half);
            icon.draw(canvas);
        } else {
            // временный значок, пока в res/drawable нет своего
            float r = half * 0.75f;
            fallback.setStrokeWidth(h * 0.04f);
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -55, 290, false, fallback);
            canvas.drawLine(cx, cy - r * 1.25f, cx, cy - r * 0.15f, fallback);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (completed) return true;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                float left = progress * travel();
                // тянуть можно только за кнопку
                if (event.getX() < left || event.getX() > left + getHeight()) return false;
                if (returnAnimator != null) returnAnimator.cancel();
                dragOffset = event.getX() - left;
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) setProgress((event.getX() - dragOffset) / travel());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) return true;
                dragging = false;
                if (event.getActionMasked() == MotionEvent.ACTION_UP && progress >= THRESHOLD) {
                    complete();
                } else {
                    slideBack();
                }
                return true;
            default:
                return true;
        }
    }

    private void complete() {
        completed = true;
        setProgress(1);
        performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        listener.onComplete(this);
    }

    private void slideBack() {
        returnAnimator = ValueAnimator.ofFloat(progress, 0);
        returnAnimator.setDuration(250);
        returnAnimator.setInterpolator(new DecelerateInterpolator());
        returnAnimator.addUpdateListener(a -> setProgress((float) a.getAnimatedValue()));
        returnAnimator.start();
    }

    private void setProgress(float value) {
        progress = Math.max(0, Math.min(1, value));
        listener.onProgress(this, progress);
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        shimmerAnimator = ValueAnimator.ofFloat(0, 1);
        shimmerAnimator.setDuration(2600);
        shimmerAnimator.setInterpolator(new LinearInterpolator());
        shimmerAnimator.setRepeatCount(ValueAnimator.INFINITE);
        shimmerAnimator.addUpdateListener(a -> {
            shimmerPhase = (float) a.getAnimatedValue();
            invalidate();
        });
        shimmerAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        shimmerAnimator.cancel();
        if (returnAnimator != null) returnAnimator.cancel();
        super.onDetachedFromWindow();
    }
}
