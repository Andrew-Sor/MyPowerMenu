package my.power.menu;

import android.app.AndroidAppHelper;
import android.content.Context;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "MyPowerMenu: ";
    private static final String SYSTEMUI = "com.android.systemui";

    private PowerMenuDialog dialog;

    @Override
    public void handleLoadPackage(LoadPackageParam lpparam) {
        if (!SYSTEMUI.equals(lpparam.packageName)) return;

        try {
            Class<?> impl = XposedHelpers.findClass(
                    "com.android.systemui.globalactions.GlobalActionsImpl", lpparam.classLoader);

            // Точка, через которую система просит SystemUI показать меню питания
            XposedBridge.hookAllMethods(impl, "showGlobalActions", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        show(param.args[0]);
                        param.setResult(null); // штатное меню не открываем
                    } catch (Throwable t) {
                        // при любой ошибке откроется обычное меню
                        XposedBridge.log(TAG + "show failed");
                        XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log(TAG + "hooked");
        } catch (Throwable t) {
            XposedBridge.log(TAG + "hook failed");
            XposedBridge.log(t);
        }
    }

    private void show(Object manager) {
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
            return;
        }
        Context context = AndroidAppHelper.currentApplication();
        PowerActions actions = new PowerActions(context, manager);
        dialog = new PowerMenuDialog(context, actions);
        dialog.show();
        actions.onShown();
    }
}
