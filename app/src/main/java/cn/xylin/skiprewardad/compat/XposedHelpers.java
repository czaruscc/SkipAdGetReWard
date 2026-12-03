package cn.xylin.skiprewardad.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reflection helpers modelled after de.robv.android.xposed.XposedHelpers.
 * The implementation is intentionally defensive: most lookups return null or
 * throw a standard reflection error, and callers decide whether that is fatal.
 */
public final class XposedHelpers {
    private XposedHelpers() {
    }

    public static Class<?> findClass(String className, ClassLoader classLoader)
            throws ClassNotFoundException {
        if (className == null) {
            throw new ClassNotFoundException("null class name");
        }
        className = className.trim();
        Class<?> primitive = primitiveClass(className);
        if (primitive != null) {
            return primitive;
        }
        if (className.endsWith("[]")) {
            return Class.forName(arrayDescriptor(className), false, classLoader);
        }
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException first) {
            int dot = className.lastIndexOf('.');
            if (dot > 0) {
                String innerName = className.substring(0, dot) + '$' + className.substring(dot + 1);
                try {
                    return Class.forName(innerName, false, classLoader);
                } catch (ClassNotFoundException ignored) {
                }
            }
            throw first;
        }
    }

    public static Class<?> findClassIfExists(String className, ClassLoader classLoader) {
        try {
            return findClass(className, classLoader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static List<Method> findMethodsByName(Class<?> clazz, String methodName) {
        List<Method> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        collectMethods(clazz, methodName, result, seen);
        return result;
    }

    private static void collectMethods(
            Class<?> clazz, String methodName, List<Method> result, Set<String> seen) {
        if (clazz == null || clazz == Object.class) {
            return;
        }
        for (Method method : clazz.getDeclaredMethods()) {
            if (!method.getName().equals(methodName)) {
                continue;
            }
            String key = methodKey(method);
            if (seen.add(key)) {
                try {
                    method.setAccessible(true);
                } catch (Throwable ignored) {
                }
                result.add(method);
            }
        }
        for (Class<?> iface : clazz.getInterfaces()) {
            collectMethods(iface, methodName, result, seen);
        }
        collectMethods(clazz.getSuperclass(), methodName, result, seen);
    }

    private static String methodKey(Method method) {
        return method.getName() + Arrays.toString(method.getParameterTypes());
    }

    public static Method findMethodExact(
            Class<?> clazz, String methodName, Class<?>... parameterTypes) {
        for (Method method : findMethodsByName(clazz, methodName)) {
            if (Arrays.equals(method.getParameterTypes(), parameterTypes)) {
                return method;
            }
        }
        throw new NoSuchMethodError(
                clazz.getName() + "#" + methodName + Arrays.toString(parameterTypes));
    }

    public static Method findMethodBestMatch(
            Class<?> clazz, String methodName, Object... args) {
        List<Method> methods = findMethodsByName(clazz, methodName);
        Method best = null;
        int bestScore = Integer.MAX_VALUE;
        for (Method method : methods) {
            if (method.getParameterCount() != args.length) {
                continue;
            }
            int score = score(method.getParameterTypes(), args);
            if (score < bestScore) {
                best = method;
                bestScore = score;
            }
        }
        if (best == null) {
            throw new NoSuchMethodError(
                    clazz.getName() + "#" + methodName + " with " + args.length + " args");
        }
        try {
            best.setAccessible(true);
        } catch (Throwable ignored) {
        }
        return best;
    }

    public static Constructor<?> findConstructorBestMatch(Class<?> clazz, Object... args) {
        Constructor<?> best = null;
        int bestScore = Integer.MAX_VALUE;
        for (Constructor<?> constructor : clazz.getDeclaredConstructors()) {
            if (constructor.getParameterCount() != args.length) {
                continue;
            }
            int score = score(constructor.getParameterTypes(), args);
            if (score < bestScore) {
                best = constructor;
                bestScore = score;
            }
        }
        if (best == null) {
            throw new NoSuchMethodError(
                    clazz.getName() + " constructor with " + args.length + " args");
        }
        try {
            best.setAccessible(true);
        } catch (Throwable ignored) {
        }
        return best;
    }

    private static int score(Class<?>[] parameterTypes, Object[] args) {
        int score = 0;
        for (int i = 0; i < parameterTypes.length; i++) {
            Class<?> parameterType = parameterTypes[i];
            Object arg = args[i];
            if (arg == null) {
                if (parameterType.isPrimitive()) {
                    return Integer.MAX_VALUE;
                }
                score += 2;
                continue;
            }
            Class<?> argType = arg.getClass();
            if (parameterType == argType) {
                continue;
            }
            if (parameterType.isPrimitive()) {
                Class<?> wrapped = wrap(parameterType);
                if (wrapped == argType) {
                    continue;
                }
                if (wrapped.isAssignableFrom(argType)) {
                    score++;
                    continue;
                }
                return Integer.MAX_VALUE;
            }
            if (parameterType.isAssignableFrom(argType)) {
                score++;
                continue;
            }
            return Integer.MAX_VALUE;
        }
        return score;
    }

    public static Object callMethod(Object target, String methodName, Object... args) {
        if (target == null) {
            throw new NullPointerException("target is null");
        }
        Method method = findMethodBestMatch(target.getClass(), methodName, args);
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw new RuntimeException(cause);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    public static Object callStaticMethod(Class<?> clazz, String methodName, Object... args) {
        Method method = findMethodBestMatch(clazz, methodName, args);
        try {
            return method.invoke(null, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw new RuntimeException(cause);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    public static Object newInstance(Class<?> clazz, Object... args) {
        Constructor<?> constructor = findConstructorBestMatch(clazz, args);
        try {
            return constructor.newInstance(args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw new RuntimeException(cause);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    public static Field findField(Class<?> clazz, String fieldName) {
        for (Class<?> current = clazz;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
            for (Class<?> iface : current.getInterfaces()) {
                try {
                    Field field = iface.getDeclaredField(fieldName);
                    field.setAccessible(true);
                    return field;
                } catch (NoSuchFieldException ignored) {
                }
            }
        }
        throw new NoSuchFieldError(clazz.getName() + "#" + fieldName);
    }

    public static Field findFirstFieldByExactType(Class<?> clazz, Class<?> type) {
        for (Class<?> current = clazz;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (field.getType() == type) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        return null;
    }

    public static Field findFieldByTypeSuffix(Object target, String suffix) {
        if (target == null) {
            return null;
        }
        for (Class<?> current = target.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (field.getType().getName().endsWith(suffix)) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        return null;
    }

    public static Object getObjectField(Object target, String fieldName) {
        try {
            return findField(target.getClass(), fieldName).get(target);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    public static Object getObjectFieldIfExists(Object target, Class<?> type) {
        if (target == null) {
            return null;
        }
        try {
            Field field = findFirstFieldByExactType(target.getClass(), type);
            return field == null ? null : field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Object getObjectFieldIfExists(Object target, String typeSuffix) {
        if (target == null) {
            return null;
        }
        try {
            Field field = findFieldByTypeSuffix(target, typeSuffix);
            return field == null ? null : field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void setObjectField(Object target, String fieldName, Object value) {
        try {
            findField(target.getClass(), fieldName).set(target, value);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    public static Object getStaticObjectField(Class<?> clazz, String fieldName) {
        try {
            return findField(clazz, fieldName).get(null);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    public static void setStaticObjectField(Class<?> clazz, String fieldName, Object value) {
        try {
            findField(clazz, fieldName).set(null, value);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    public static void findAndHookMethod(
            Class<?> clazz, String methodName, Object... parameterTypesAndCallback) {
        if (parameterTypesAndCallback == null || parameterTypesAndCallback.length == 0) {
            throw new IllegalArgumentException("missing callback");
        }
        Object last = parameterTypesAndCallback[parameterTypesAndCallback.length - 1];
        if (!(last instanceof XC_MethodHook)) {
            throw new IllegalArgumentException("last argument must be XC_MethodHook");
        }
        Class<?>[] parameterTypes = resolveParameterTypes(
                parameterTypesAndCallback, parameterTypesAndCallback.length - 1, clazz.getClassLoader());
        XposedBridge.hookMethod(
                findMethodExact(clazz, methodName, parameterTypes), (XC_MethodHook) last);
    }

    public static void findAndHookMethod(
            String className, ClassLoader classLoader, String methodName,
            Object... parameterTypesAndCallback) throws ClassNotFoundException {
        findAndHookMethod(findClass(className, classLoader), methodName, parameterTypesAndCallback);
    }

    public static void findAndHookConstructor(
            Class<?> clazz, Object... parameterTypesAndCallback) {
        if (parameterTypesAndCallback == null || parameterTypesAndCallback.length == 0) {
            throw new IllegalArgumentException("missing callback");
        }
        Object last = parameterTypesAndCallback[parameterTypesAndCallback.length - 1];
        if (!(last instanceof XC_MethodHook)) {
            throw new IllegalArgumentException("last argument must be XC_MethodHook");
        }
        Class<?>[] parameterTypes = resolveParameterTypes(
                parameterTypesAndCallback, parameterTypesAndCallback.length - 1, clazz.getClassLoader());
        Constructor<?> constructor = null;
        for (Constructor<?> candidate : clazz.getDeclaredConstructors()) {
            if (Arrays.equals(candidate.getParameterTypes(), parameterTypes)) {
                constructor = candidate;
                break;
            }
        }
        if (constructor == null) {
            throw new NoSuchMethodError(
                    clazz.getName() + " constructor" + Arrays.toString(parameterTypes));
        }
        constructor.setAccessible(true);
        XposedBridge.hookMethod(constructor, (XC_MethodHook) last);
    }

    private static Class<?>[] resolveParameterTypes(
            Object[] values, int count, ClassLoader classLoader) {
        Class<?>[] result = new Class<?>[count];
        for (int i = 0; i < count; i++) {
            Object value = values[i];
            if (value instanceof Class) {
                result[i] = (Class<?>) value;
            } else if (value instanceof String) {
                try {
                    result[i] = findClass((String) value, classLoader);
                } catch (ClassNotFoundException e) {
                    throw new IllegalArgumentException("class not found: " + value, e);
                }
            } else {
                throw new IllegalArgumentException("parameter type must be Class or String: " + value);
            }
        }
        return result;
    }

    private static Class<?> primitiveClass(String name) {
        switch (name) {
            case "boolean": return boolean.class;
            case "byte": return byte.class;
            case "char": return char.class;
            case "short": return short.class;
            case "int": return int.class;
            case "long": return long.class;
            case "float": return float.class;
            case "double": return double.class;
            case "void": return void.class;
            default: return null;
        }
    }

    private static Class<?> wrap(Class<?> primitive) {
        if (primitive == boolean.class) return Boolean.class;
        if (primitive == byte.class) return Byte.class;
        if (primitive == char.class) return Character.class;
        if (primitive == short.class) return Short.class;
        if (primitive == int.class) return Integer.class;
        if (primitive == long.class) return Long.class;
        if (primitive == float.class) return Float.class;
        if (primitive == double.class) return Double.class;
        if (primitive == void.class) return Void.class;
        return primitive;
    }

    private static String arrayDescriptor(String name) {
        int dimensions = 0;
        while (name.endsWith("[]")) {
            dimensions++;
            name = name.substring(0, name.length() - 2);
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < dimensions; i++) {
            builder.append('[');
        }
        Class<?> primitive = primitiveClass(name);
        if (primitive != null) {
            builder.append(arrayPrimitiveCode(primitive));
        } else {
            builder.append('L').append(name).append(';');
        }
        return builder.toString();
    }

    private static char arrayPrimitiveCode(Class<?> primitive) {
        if (primitive == boolean.class) return 'Z';
        if (primitive == byte.class) return 'B';
        if (primitive == char.class) return 'C';
        if (primitive == short.class) return 'S';
        if (primitive == int.class) return 'I';
        if (primitive == long.class) return 'J';
        if (primitive == float.class) return 'F';
        if (primitive == double.class) return 'D';
        return 'V';
    }
}
