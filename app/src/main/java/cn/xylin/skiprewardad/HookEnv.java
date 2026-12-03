package cn.xylin.skiprewardad;

import io.github.libxposed.api.XposedInterface;

/**
 * Per-process information passed to every hook. The legacy module used a
 * Context for this, but the modern API gives us the package name and the
 * package class loader directly, which is more reliable on Android 14+.
 */
public final class HookEnv {
    public final XposedInterface xposed;
    public final String packageName;
    public final String processName;
    public final ClassLoader classLoader;

    public HookEnv(
            XposedInterface xposed, String packageName, String processName, ClassLoader classLoader) {
        this.xposed = xposed;
        this.packageName = packageName;
        this.processName = processName;
        this.classLoader = classLoader;
    }
}
