package my.power.menu;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceControl;
import android.view.Window;
import android.view.WindowManager;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Полноэкранное окно поверх всего, в том числе экрана блокировки. */
final class PowerMenuDialog extends Dialog implements PowerMenuView.Host {

    // скрытый тип окна TYPE_VOLUME_OVERLAY, у SystemUI есть на него права
    private static final int WINDOW_TYPE = 2020;
    private static final int BLUR_RADIUS_DP = 20;
    private static final int ANIMATION_MS = 220;

    private final PowerActions actions;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final PowerMenuView view;

    private ValueAnimator animator;
    private boolean windowBlur;
    private boolean closing;
    private int blurRadius;
    private float shown; // 0 = меню скрыто, 1 = показано полностью

    // закрываемся при выключении экрана и кнопке «Домой»
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            dismiss();
        }
    };

    PowerMenuDialog(Context context, PowerActions actions) {
        super(context, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        this.actions = actions;

        view = new PowerMenuView(getContext(), actions, this);
        setContentView(view);

        Window window = getWindow();
        window.setType(WINDOW_TYPE);
        window.setFormat(PixelFormat.TRANSLUCENT);
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
        // прозрачные системные панели: без этого жестовая панель чёрная
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setNavigationBarContrastEnforced(false);
        window.setWindowAnimations(0); // анимацию делаем сами
        window.setDecorFitsSystemWindows(false);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT);

        WindowManager.LayoutParams params = window.getAttributes();
        params.setFitInsetsTypes(0); // под статус-бар и навигацию тоже
        params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        window.setAttributes(params);

        setOnDismissListener(d -> {
            getContext().unregisterReceiver(receiver);
            actions.onHidden();
        });
    }

    @Override
    public void show() {
        windowBlur = getContext().getSystemService(WindowManager.class)
                .isCrossWindowBlurEnabled();
        blurRadius = Math.round(BLUR_RADIUS_DP
                * getContext().getResources().getDisplayMetrics().density);
        if (windowBlur) getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);

        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        getContext().registerReceiver(receiver, filter);

        view.setAlpha(0);
        super.show();
        XposedBridge.log("MyPowerMenu: cross-window blur = " + windowBlur);
        // поверхность для запасного размытия появляется только после первого кадра
        view.postDelayed(() -> {
            if (!closing) animateTo(1, null);
        }, 32);
    }

    /** Сначала плавно гасим меню, потом убираем окно. */
    @Override
    public void dismiss() {
        if (closing || !isShowing()) return;
        closing = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        animateTo(0, super::dismiss);
    }

    private void animateTo(float target, Runnable end) {
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(shown, target);
        animator.setDuration(ANIMATION_MS);
        animator.addUpdateListener(a -> {
            shown = (float) a.getAnimatedValue();
            view.setAlpha(shown);
            applyBlur(Math.round(blurRadius * shown));
        });
        if (end != null) {
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    end.run();
                }
            });
        }
        animator.start();
    }

    private void applyBlur(int radius) {
        try {
            Window window = getWindow();
            if (windowBlur) {
                WindowManager.LayoutParams params = window.getAttributes();
                params.setBlurBehindRadius(radius);
                window.setAttributes(params);
                return;
            }
            // запасной путь: размытие напрямую на поверхности, как делает SystemUI
            Object root = XposedHelpers.callMethod(window.getDecorView(), "getViewRootImpl");
            SurfaceControl surface =
                    (SurfaceControl) XposedHelpers.callMethod(root, "getSurfaceControl");
            if (surface == null || !surface.isValid()) return;
            try (SurfaceControl.Transaction transaction = new SurfaceControl.Transaction()) {
                XposedHelpers.callMethod(transaction, "setBackgroundBlurRadius", surface, radius);
                transaction.apply();
            }
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    @Override
    public void close() {
        dismiss();
    }

    @Override
    public void run(Runnable action, boolean closeFirst) {
        if (closeFirst) {
            dismiss();
            handler.postDelayed(() -> safely(action), ANIMATION_MS + 100);
        } else {
            // при выключении держим чёрный экран, пока система не покажет своё окно
            safely(action);
            handler.postDelayed(this::dismiss, 1500);
        }
    }

    private void safely(Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }
}
