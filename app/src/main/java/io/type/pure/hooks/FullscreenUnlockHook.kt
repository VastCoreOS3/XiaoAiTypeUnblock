package io.type.pure.hooks

import android.content.Context
import io.github.libxposed.api.XposedInterface
import io.type.pure.util.XposedUtils

object FullscreenUnlockHook {
    private const val TAG = "[Fullscreen]"

    private const val INJECTOR = "android.inputmethodservice.InputMethodServiceInjector"

    fun install(module: XposedInterface, classLoader: ClassLoader) {
        val injector = XposedUtils.findClass(INJECTOR, classLoader, initialize = false)
        if (injector == null) {
            XposedUtils.logError(module, "$TAG $INJECTOR not found; the bottom bar cannot be unlocked")
            return
        }

        if (unlockImeSupport(module, injector)) {
            XposedUtils.log(module, "$TAG support opened; MIUI builds the bottom bar itself")
        }
    }

    private fun unlockImeSupport(module: XposedInterface, clazz: Class<*>): Boolean {
        val flagOk = setSupportFlag(module, clazz)
        val hooked = hookIsImeSupport(module, clazz)
        val imeOk = flagOk || hooked > 0
        when {
            hooked > 0 -> XposedUtils.log(module, "$TAG isImeSupport() forced true ($hooked site(s))")
            flagOk -> XposedUtils.logWarn(
                module, "$TAG isImeSupport not hooked on ${clazz.name}; relying on sIsImeSupport"
            )
        }

        val bottomOk = setBottomSupportFlag(module, clazz)
        if (imeOk && bottomOk) return true

        XposedUtils.logError(
            module,
            "$TAG support incomplete on ${clazz.name}: imeSupport=$imeOk (sIsImeSupport=$flagOk, " +
                "hookSites=$hooked) bottomSupport=$bottomOk; no bottom bar"
        )
        return false
    }

    private fun setSupportFlag(module: XposedInterface, clazz: Class<*>): Boolean = runCatching {
        val field = clazz.getDeclaredField("sIsImeSupport").apply { isAccessible = true }
        field.setInt(null, 1)
        if (field.getInt(null) != 1) {
            XposedUtils.logWarn(module, "$TAG sIsImeSupport write did not take effect on ${clazz.name}")
            false
        } else {
            XposedUtils.log(module, "$TAG sIsImeSupport = 1 on ${clazz.name}")
            true
        }
    }.getOrElse {
        XposedUtils.logWarn(module, "$TAG No usable sIsImeSupport on ${clazz.name}: $it")
        false
    }

    private fun setBottomSupportFlag(module: XposedInterface, clazz: Class<*>): Boolean = runCatching {
        val field = clazz.getDeclaredField("sIsMiuiBottomSupport").apply { isAccessible = true }
        if (field.getBoolean(null)) {
            XposedUtils.log(module, "$TAG sIsMiuiBottomSupport already true on ${clazz.name}")
            true
        } else {
            field.setBoolean(null, true)
            if (field.getBoolean(null)) {
                XposedUtils.log(module, "$TAG sIsMiuiBottomSupport forced true on ${clazz.name}")
                true
            } else {
                XposedUtils.logWarn(module, "$TAG sIsMiuiBottomSupport write did not take effect on ${clazz.name}")
                false
            }
        }
    }.getOrElse {
        XposedUtils.logWarn(
            module, "$TAG sIsMiuiBottomSupport not found on ${clazz.name}: cannot confirm; no bottom bar"
        )
        false
    }

    private fun hookIsImeSupport(module: XposedInterface, clazz: Class<*>): Int {
        val method = XposedUtils.findMethodExact(clazz, "isImeSupport", Context::class.java)
        if (method == null) {
            XposedUtils.logWarn(module, "$TAG isImeSupport(Context) not found on ${clazz.name}")
            return 0
        }
        if (method.returnType != java.lang.Boolean.TYPE) {
            XposedUtils.logWarn(
                module, "$TAG isImeSupport(Context) returns ${method.returnType.name} on ${clazz.name}; not hooked"
            )
            return 0
        }
        return if (XposedUtils.hook(module, method, TAG) { true } != null) 1 else 0
    }
}
