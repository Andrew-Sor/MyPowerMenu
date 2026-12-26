package my.power.menu;

import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceControl;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Полноэкранное окно поверх всего, в том числе экрана блокировки. */
final class PowerMenuDialog extends Dialog implements PowerMenuView.Host {

    // скрытый тип окна TYPE_VOLUME_OVERLAY, у SystemUI есть на него права
    private static final int WINDOW_TYPE = 2020;
    private static final int BLUR_RADIUS_DP = 40;

    private final PowerActions actions;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final PowerMenuView view;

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
        boolean windowBlur = getContext().getSystemService(WindowManager.class)
                .isCrossWindowBlurEnabled();
        int radius = Math.round(BLUR_RADIUS_DP
                * getContext().getResources().getDisplayMetrics().density);
        if (windowBlur) {
            Window window = getWindow();
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.setBlurBehindRadius(radius);
            window.setAttributes(params);
        }

        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        getContext().registerReceiver(receiver, filter);

        view.setAlpha(0);
        super.show();
        view.animate().alpha(1).setDuration(220).start();

        XposedBridge.log("MyPowerMenu: cross-window blur = " + windowBlur);
        // запасной путь: размытие напрямую на поверхности, как делает SystemUI
        if (!windowBlur) view.postDelayed(() -> blurSurface(radius), 32);
    }

    private void blurSurface(int radius) {
        try {
            View decor = getWindow().getDecorView();
            Object root = XposedHelpers.callMethod(decor, "getViewRootImpl");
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
            handler.postDelayed(() -> safely(action), 100);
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
