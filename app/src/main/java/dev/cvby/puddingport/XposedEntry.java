package dev.cvby.puddingport;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;
/** Diagnostic-only entry: no system hooks are active in this scaffold. */
public final class XposedEntry implements IXposedHookLoadPackage {
    @Override public void handleLoadPackage(LoadPackageParam p) {
        if ("com.android.settings".equals(p.packageName) || "com.android.bluetooth".equals(p.packageName))
            XposedBridge.log("PuddingPodsPort: scaffold loaded in " + p.packageName + "; no hooks installed");
    }
}
