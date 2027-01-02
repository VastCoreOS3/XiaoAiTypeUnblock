package io.type.pure.hooks

import io.github.libxposed.api.XposedInterface
import io.type.pure.util.XposedUtils

object AiAbilityUnlockHook {
    private const val TAG = "[AI Ability]"

    private const val AI_DETAIL_CLASS = "com.xiaomi.taiyi.sdk.base.data.AIDetail"

    private val GATE_METHODS = arrayOf("isSupport", "isAvailable")

    fun install(module: XposedInterface, classLoader: ClassLoader) {
        val aiDetailClass = XposedUtils.findClass(AI_DETAIL_CLASS, classLoader)
        if (aiDetailClass == null) {
            XposedUtils.logWarn(module, "$TAG $AI_DETAIL_CLASS not found; skipping")
            return
        }

        var installed = 0
        for (methodName in GATE_METHODS) {
            val method = XposedUtils.findMethodExact(aiDetailClass, methodName)
            if (method == null) {
                XposedUtils.logWarn(module, "$TAG AIDetail.$methodName() not found")
                continue
            }

            val handle = XposedUtils.hook(
                module, method, TAG, label = "AIDetail.$methodName()"
            ) { true }
            if (handle != null) installed++
        }

        if (installed == 0) {
            XposedUtils.logWarn(module, "$TAG No AIDetail gate methods hooked")
        }
    }
}
