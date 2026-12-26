package my.power.menu;

import android.content.Context;
import android.graphics.Color;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

/** Слайдеры и кнопка отмены поверх затемнения. */
final class PowerMenuView extends ViewGroup implements SlideView.Listener {

    interface Host {
        void close();
        /** closeFirst: убрать меню до действия, чтобы не закрывать системные окна. */
        void run(Runnable action, boolean closeFirst);
    }

    private static final int BASE_DIM = 0x66;

    private final Host host;
    private final List<SlideView> sliders = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final List<Boolean> closeFirst = new ArrayList<>();
    private final CloseButton closeButton;

    PowerMenuView(Context context, PowerActions power, Host host) {
        super(context);
        this.host = host;
        setMotionEventSplittingEnabled(false); // только один слайдер за раз
        setDim(0);

        add("Выключить", "ic_power_off", power::shutdown, false);
        add("Перезагрузить", "ic_reboot", power::reboot, false);
        add("Безопасный режим", "ic_safe_mode", power::safeMode, true);
        add("Рекавери", "ic_recovery", power::recovery, true);
        add("Перезапуск SystemUI", "ic_systemui", power::restartSystemUi, true);

        closeButton = new CloseButton(context, Icons.load(context, "ic_close"));
        closeButton.setOnClickListener(v -> host.close());
        addView(closeButton);
    }

    private void add(String text, String iconName, Runnable action, boolean close) {
        SlideView slider = new SlideView(getContext(), text,
                Icons.load(getContext(), iconName), this);
        sliders.add(slider);
        actions.add(action);
        closeFirst.add(close);
        addView(slider);
    }

    private void setDim(float progress) {
        int alpha = Math.round(BASE_DIM + (255 - BASE_DIM) * progress);
        setBackgroundColor(Color.argb(alpha, 0, 0, 0));
    }

    @Override
    public void onProgress(SlideView active, float progress) {
        setDim(progress);
        for (SlideView slider : sliders) {
            if (slider != active) slider.setAlpha(1 - progress);
        }
        closeButton.setAlpha(1 - progress);
    }

    @Override
    public void onComplete(SlideView view) {
        int index = sliders.indexOf(view);
        setEnabled(false);
        closeButton.setEnabled(false);
        host.run(actions.get(index), closeFirst.get(index));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        float density = getResources().getDisplayMetrics().density;
        int width = r - l;
        int height = b - t;

        // в альбомной ориентации слайдеры идут в два столбца
        int columns = width > height ? 2 : 1;
        int rows = (sliders.size() + columns - 1) / columns;

        // размеры в dp с iOS-референса; на маленьком экране всё пропорционально меньше
        float neededHeight = rows * 68 + (rows - 1) * 22 + 90 + 120;
        float neededWidth = columns * 248 + (columns + 1) * 16;
        float unit = density * Math.min(1f,
                Math.min(height / density / neededHeight, width / density / neededWidth));

        int sliderW = Math.round(248 * unit);
        int sliderH = Math.round(68 * unit);
        int gap = Math.round(22 * unit);
        int closeW = Math.round(82 * unit);
        int closeH = Math.round(86 * unit);

        int closeTop = Math.min(Math.round(height * 0.82f - 29 * unit),
                Math.round(height - closeH - 24 * unit));
        int stack = rows * sliderH + (rows - 1) * gap;
        int top = Math.max(0, (closeTop - stack) / 2);
        int left = (width - columns * sliderW - (columns - 1) * gap) / 2;

        for (int i = 0; i < sliders.size(); i++) {
            int row = i / columns;
            boolean lonely = columns == 2 && i == sliders.size() - 1 && i % 2 == 0;
            int x = lonely ? (width - sliderW) / 2 : left + (i % columns) * (sliderW + gap);
            int y = top + row * (sliderH + gap);
            layoutChild(sliders.get(i), x, y, sliderW, sliderH);
        }
        layoutChild(closeButton, (width - closeW) / 2, closeTop, closeW, closeH);
    }

    private void layoutChild(android.view.View child, int x, int y, int w, int h) {
        child.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        child.layout(x, y, x + w, y + h);
    }
}
