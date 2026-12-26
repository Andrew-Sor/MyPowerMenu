package my.power.menu;

import android.content.Context;
import android.os.PowerManager;
import android.os.Process;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Все действия меню. */
final class PowerActions {

    private final Context context;
    private final Object manager; // системный GlobalActionsManager
    private final Handler handler = new Handler(Looper.getMainLooper());

    PowerActions(Context context, Object manager) {
        this.context = context;
        this.manager = manager;
    }

    // Без этого вызова система через несколько секунд решит, что меню не открылось,
    // и покажет запасное
    void onShown() {
        XposedHelpers.callMethod(manager, "onGlobalActionsShown");
    }

    void onHidden() {
        XposedHelpers.callMethod(manager, "onGlobalActionsHidden");
    }

    void shutdown() {
        XposedHelpers.callMethod(manager, "shutdown");
    }

    void reboot() {
        reboot(null, "svc power reboot");
    }

    // системный reboot(true) на этой прошивке не срабатывает, поэтому делаем через root
    // то же, что делает Android: ставим флаг safe mode и перезагружаемся
    void safeMode() {
        runAsRoot("setprop persist.sys.safemode 1 && svc power reboot");
    }

    void recovery() {
        reboot("recovery", "svc power reboot recovery");
    }

    /** Напрямую через PowerManager; если у SystemUI нет права, то через root. */
    private void reboot(String reason, String rootCommand) {
        // в отдельном потоке: при успехе вызов не возвращается
        new Thread(() -> {
            try {
                context.getSystemService(PowerManager.class).reboot(reason);
            } catch (Throwable t) {
                XposedBridge.log("MyPowerMenu: PowerManager reboot failed, trying su: " + t);
                runAsRoot(rootCommand);
            }
        }).start();
    }

    private void runAsRoot(String command) {
        new Thread(() -> {
            try {
                int code = new ProcessBuilder("su", "-c", command).start().waitFor();
                if (code != 0) throw new IllegalStateException("su exit code " + code);
            } catch (Throwable t) {
                XposedBridge.log("MyPowerMenu: root command failed: " + command);
                XposedBridge.log(t);
                handler.post(() -> Toast.makeText(context,
                        "Нет root-доступа для SystemUI", Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    void restartSystemUi() {
        onHidden();
        // небольшая пауза, чтобы система успела получить onHidden
        handler.postDelayed(() -> Process.killProcess(Process.myPid()), 150);
    }
}
