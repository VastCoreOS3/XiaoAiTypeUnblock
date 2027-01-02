package io.type.pure.util

import android.annotation.SuppressLint
import java.lang.reflect.Method

object SystemPropertiesAccess {
    private val get: Method? by lazy {
        runCatching {
            @SuppressLint("PrivateApi")
            Class.forName("android.os.SystemProperties")
                .getDeclaredMethod("get", String::class.java, String::class.java)
                .apply { isAccessible = true }
        }.getOrNull()
    }

    operator fun get(prop: String, default: String): String =
        runCatching { get?.invoke(null, prop, default) as? String }.getOrNull() ?: default
}
