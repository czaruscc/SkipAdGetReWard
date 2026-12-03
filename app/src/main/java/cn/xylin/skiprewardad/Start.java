package cn.xylin.skiprewardad;

import android.util.Log;

import cn.xylin.skiprewardad.compat.XposedBridge;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;

/**
 * Modern libxposed entry point. The class is listed in
 * META-INF/xposed/java_init.list and must extend XposedModule.
 */
public class Start extends XposedModule {
    private static final String TAG = "SkipRewardAd";
    private static final String MODULE_PACKAGE = "cn.xylin.skiprewardad";

    private String processName = "";

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        processName = param.getProcessName();
        XposedBridge.init(this);
        log(Log.INFO, TAG, "module loaded in " + processName);
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!param.isFirstPackage()) {
            return;
        }
        String packageName = param.getPackageName();
        if (MODULE_PACKAGE.equals(packageName) || "android".equals(packageName)) {
            return;
        }
        try {
            HookManager.install(new HookEnv(
                    this, packageName, processName, param.getClassLoader()));
        } catch (Throwable throwable) {
            log(Log.ERROR, TAG, "failed to install hooks for " + packageName, throwable);
        }
    }
}
