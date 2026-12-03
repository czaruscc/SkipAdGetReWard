# libxposed / modern Xposed API
-dontwarn io.github.libxposed.annotation.**
# Keep the entry-point class name stable so META-INF/xposed/java_init.list always
# matches it, even if resource-content adaptation is skipped or behaves
# differently across R8 versions. allowoptimization is enough here; we do NOT
# allow obfuscation of the module entry class.
-keep,allowoptimization public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
}
-adaptresourcefilecontents META-INF/xposed/java_init.list

# Keep annotations and generic signatures used by reflection.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Our hook classes are instantiated directly from Start, but keep names stable
# to make crash reports and LSPosed logs readable.
-keep class cn.xylin.skiprewardad.hook.** { *; }
-keep class cn.xylin.skiprewardad.compat.** { *; }
