package cn.xylin.skiprewardad.compat;

import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import io.github.libxposed.api.XposedInterface;

/**
 * Minimal replacement for de.robv.android.xposed.XposedBridge built on the
 * modern libxposed API. Only the pieces used by this module are implemented.
 */
public final class XposedBridge {
    private static final String TAG = "SkipRewardAd";

    private static volatile XposedInterface xposed;

    private XposedBridge() {
    }

    public static void init(XposedInterface xposedInterface) {
        xposed = xposedInterface;
    }

    public static void log(String message) {
        XposedInterface api = xposed;
        if (api != null) {
            api.log(Log.INFO, TAG, message);
        }
    }

    public static void log(Throwable throwable) {
        XposedInterface api = xposed;
        if (api != null) {
            api.log(Log.ERROR, TAG, "hook failure", throwable);
        }
    }

    public static Set<XposedInterface.HookHandle> hookAllMethods(
            Class<?> clazz, String methodName, XC_MethodHook callback) {
        Set<XposedInterface.HookHandle> handles = new HashSet<>();
        if (clazz == null) {
            return handles;
        }
        for (Method method : XposedHelpers.findMethodsByName(clazz, methodName)) {
            XposedInterface.HookHandle handle = hookMethod(method, callback);
            if (handle != null) {
                handles.add(handle);
            }
        }
        return handles;
    }

    public static Set<XposedInterface.HookHandle> hookAllConstructors(
            Class<?> clazz, XC_MethodHook callback) {
        Set<XposedInterface.HookHandle> handles = new HashSet<>();
        if (clazz == null) {
            return handles;
        }
        for (Constructor<?> constructor : clazz.getDeclaredConstructors()) {
            XposedInterface.HookHandle handle = hookMethod(constructor, callback);
            if (handle != null) {
                handles.add(handle);
            }
        }
        return handles;
    }

    public static XposedInterface.HookHandle hookMethod(
            Executable executable, XC_MethodHook callback) {
        XposedInterface api = xposed;
        if (api == null || executable == null || callback == null) {
            return null;
        }
        try {
            return api.hook(executable)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        XC_MethodHook.MethodHookParam param = new XC_MethodHook.MethodHookParam();
                        param.method = chain.getExecutable();
                        param.thisObject = chain.getThisObject();
                        param.args = chain.getArgs().toArray();

                        try {
                            callback.beforeHookedMethod(param);
                        } catch (Throwable throwable) {
                            log(throwable);
                            param.setThrowable(throwable);
                        }
                        if (param.hasThrowable()) {
                            throw param.getThrowable();
                        }

                        Object result = null;
                        Throwable original = null;
                        if (param.isReturnEarly()) {
                            result = param.getResult();
                        } else {
                            try {
                                result = chain.proceed(param.args);
                            } catch (Throwable throwable) {
                                original = throwable;
                            }
                        }

                        // Match legacy Xposed: an after-hook still runs when the
                        // original method throws, and it may clear or replace the
                        // exception via setResult()/setThrowable().
                        if (original == null) {
                            param.setResult(result);
                        } else {
                            param.setThrowable(original);
                        }
                        param.setReturnEarly(false);
                        try {
                            callback.afterHookedMethod(param);
                        } catch (Throwable throwable) {
                            log(throwable);
                            param.setThrowable(throwable);
                        }
                        if (param.hasThrowable()) {
                            throw param.getThrowable();
                        }
                        return param.getResult();
                    });
        } catch (Throwable throwable) {
            log(throwable);
            return null;
        }
    }
}
