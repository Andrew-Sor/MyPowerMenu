package my.power.menu;

import android.content.Context;
import android.graphics.drawable.Drawable;

import de.robv.android.xposed.XposedBridge;

/** Значки из res/drawable самого модуля (код работает внутри SystemUI). */
final class Icons {

    private static final String PACKAGE = "my.power.menu";

    /** null, если файла с таким именем нет. */
    static Drawable load(Context context, String name) {
        try {
            Context module = context.createPackageContext(PACKAGE, 0);
            int id = module.getResources().getIdentifier(name, "drawable", PACKAGE);
            return id == 0 ? null : module.getDrawable(id);
        } catch (Throwable t) {
            XposedBridge.log(t);
            return null;
        }
    }
}
