package cn.xylin.skiprewardad.compat;

import java.lang.reflect.Member;

/**
 * Small compatibility layer that keeps the familiar legacy Xposed hook style
 * (beforeHookedMethod / afterHookedMethod) on top of the modern libxposed
 * interceptor API. This makes the ad hooks easy to read and maintain while
 * still targeting API 101/102.
 */
public abstract class XC_MethodHook {
    public static final int PRIORITY_DEFAULT = 50;
    public static final int PRIORITY_HIGHEST = 10000;
    public static final int PRIORITY_LOWEST = -10000;

    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
    }

    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
    }

    public static final class MethodHookParam {
        public Member method;
        public Object thisObject;
        public Object[] args;

        private Object result;
        private Throwable throwable;
        private boolean returnEarly;

        public Object getResult() {
            return result;
        }

        public void setResult(Object result) {
            this.result = result;
            this.throwable = null;
            this.returnEarly = true;
        }

        public Object getResultOrThrowable() throws Throwable {
            if (throwable != null) {
                throw throwable;
            }
            return result;
        }

        public Throwable getThrowable() {
            return throwable;
        }

        public boolean hasThrowable() {
            return throwable != null;
        }

        public void setThrowable(Throwable throwable) {
            this.throwable = throwable;
            this.returnEarly = true;
        }

        public boolean isReturnEarly() {
            return returnEarly;
        }

        public void setReturnEarly(boolean returnEarly) {
            this.returnEarly = returnEarly;
        }
    }
}
