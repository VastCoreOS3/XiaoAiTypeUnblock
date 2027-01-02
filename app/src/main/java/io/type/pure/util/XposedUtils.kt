package io.type.pure.util

import android.util.Log
import io.github.libxposed.api.XposedInterface
import io.type.pure.BuildConfig
import java.io.File
import java.lang.reflect.Method

object XposedUtils {
    private const val TAG = "XiaoAiTypeUnblock"

    fun log(module: XposedInterface, msg: String) {
        module.log(Log.INFO, TAG, msg)
    }

    fun logWarn(module: XposedInterface, msg: String) {
        module.log(Log.WARN, TAG, msg)
    }

    fun logError(module: XposedInterface, msg: String, tr: Throwable? = null) {
        if (tr != null) {
            module.log(Log.ERROR, TAG, msg, tr)
        } else {
            module.log(Log.ERROR, TAG, msg)
        }
    }

    fun hook(
        module: XposedInterface,
        method: Method,
        tag: String,
        handler: (XposedInterface.Chain) -> Any?
    ): XposedInterface.HookHandle? =
        hook(module, method, tag, "${method.declaringClass.name}.${method.name}", null, handler)

    fun hook(
        module: XposedInterface,
        method: Method,
        tag: String,
        label: String,
        onFailure: ((Throwable) -> Unit)? = null,
        handler: (XposedInterface.Chain) -> Any?
    ): XposedInterface.HookHandle? = try {
        module.hook(method).intercept { chain -> handler(chain) }.also {
            log(module, "$tag Hooked $label")
        }
    } catch (t: Throwable) {
        onFailure?.invoke(t)
        logError(module, "$tag Failed to hook $label", t)
        null
    }

    fun moduleStamp(module: XposedInterface): String {
        val apk = runCatching { File(module.moduleApplicationInfo.sourceDir) }.getOrNull()
        return "${BuildConfig.VERSION_CODE}:${apk?.length() ?: 0}:${apk?.lastModified() ?: 0}"
    }

    fun findClass(className: String, classLoader: ClassLoader, initialize: Boolean = false): Class<*>? {
        return try {
            Class.forName(className, initialize, classLoader)
        } catch (t: Throwable) {
            null
        }
    }

    fun findMethodExact(clazz: Class<*>, methodName: String, vararg parameterTypes: Class<*>): Method? {
        return try {
            clazz.getDeclaredMethod(methodName, *parameterTypes).apply {
                isAccessible = true
            }
        } catch (t: Throwable) {
            null
        }
    }
}
