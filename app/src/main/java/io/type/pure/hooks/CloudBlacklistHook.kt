package io.type.pure.hooks

import io.github.libxposed.api.XposedInterface
import io.type.pure.compat.HostSymbols
import io.type.pure.util.XposedUtils
import java.lang.reflect.Method

object CloudBlacklistHook {
    private const val TAG = "[Cloud Blacklist]"

    private const val ATTACH_UPDATE = "onPyCloudAttachUpdate"

    private val LEGACY_ATTACH_CLASSES = listOf("c1", "d1")

    private const val PINYIN_ATTACH_RESULT = "com.iflytek.inputmethod.smart.api.entity.PinyinCloudAttachResult"

    fun install(module: XposedInterface, classLoader: ClassLoader) {
        hookAttachUpdate(module, classLoader)
        hookPinyinAttachResult(module, classLoader)
    }

    private fun hookAttachUpdate(module: XposedInterface, classLoader: ClassLoader) {
        val method = HostSymbols.method(HostSymbols.CLOUD_BLACKLIST) ?: legacyAttachMethod(classLoader)
        if (method == null) {
            XposedUtils.logWarn(module, "$TAG $ATTACH_UPDATE implementation not found")
            return
        }

        hookMethod(module, method, HostSymbols.CLOUD_BLACKLIST) { chain ->
            chain.proceed(arrayOf(chain.getArg(0), "", "", chain.getArg(3), chain.getArg(4)))
        }
    }

    private fun legacyAttachMethod(classLoader: ClassLoader): Method? =
        LEGACY_ATTACH_CLASSES.firstNotNullOfOrNull { simpleName ->
            XposedUtils.findClass("com.iflytek.inputmethod.smartengine.$simpleName", classLoader)
                ?.let { clazz ->
                    XposedUtils.findMethodExact(
                        clazz, ATTACH_UPDATE,
                        Integer.TYPE, String::class.java, String::class.java,
                        String::class.java, String::class.java
                    )
                }
        }

    private fun hookPinyinAttachResult(module: XposedInterface, classLoader: ClassLoader) {
        val clazz = XposedUtils.findClass(PINYIN_ATTACH_RESULT, classLoader) ?: return

        XposedUtils.findMethodExact(clazz, "getBlackListStr")?.let { getter ->
            hookMethod(module, getter) { "" }
        }
        XposedUtils.findMethodExact(clazz, "setBlackListStr", String::class.java)?.let { setter ->
            hookMethod(module, setter) { chain -> chain.proceed(arrayOf("")) }
        }
    }

    private fun hookMethod(
        module: XposedInterface,
        method: Method,
        key: String? = null,
        handler: (XposedInterface.Chain) -> Any?
    ) {
        val onFailure: ((Throwable) -> Unit)? =
            if (key == null) null else { failure -> HostSymbols.markUnavailable(key, failure) }
        XposedUtils.hook(
            module, method, TAG, "${method.declaringClass.name}.${method.name}",
            onFailure = onFailure, handler = handler
        )
    }
}
