package my.power.menu;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Круглая кнопка отмены с подписью под ней. */
final class CloseButton extends View {

    private final Drawable icon;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    CloseButton(Context context, Drawable icon) {
        super(context);
        this.icon = icon;
        setContentDescription("Отмена");
        setClickable(true);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float r = getWidth() * 0.35f; // круг занимает 70% ширины, остальное под подпись
        float unit = r / 29f;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(isPressed() ? 0xFFCCCCCC : 0xFFFFFFFF);
        canvas.drawCircle(cx, r, r, paint);

        if (icon != null) {
            int half = Math.round(r * 0.42f);
            icon.setBounds(Math.round(cx) - half, Math.round(r) - half,
                    Math.round(cx) + half, Math.round(r) + half);
            icon.draw(canvas);
        } else {
            float c = r * 0.3f;
            paint.setColor(0xFF1C2B33);
            paint.setStrokeWidth(3 * unit);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(cx - c, r - c, cx + c, r + c, paint);
            canvas.drawLine(cx - c, r + c, cx + c, r - c, paint);
        }

        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(14 * unit);
        canvas.drawText("Отмена", cx, 2 * r + 22 * unit, paint);
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        invalidate();
    }
}
