package io.type.pure.hooks

import android.app.Activity
import android.content.Context
import android.os.Bundle
import io.github.libxposed.api.XposedInterface
import io.type.pure.compat.HostSymbols
import io.type.pure.compat.TargetCompatibility
import io.type.pure.compat.TargetGeneration
import io.type.pure.util.XposedUtils
import java.lang.reflect.Modifier

object HyperOsVersionHook {
    private const val TAG = "[HyperOS Unblock]"

    private const val PROP_OS_VERSION_CODE = "ro.mi.os.version.code"
    private const val PROP_OS_VERSION_NAME = "ro.mi.os.version.name"
    private const val PROP_OS_VERSION_INCREMENTAL = "ro.mi.os.version.incremental"
    private const val PROP_MIUI_VERSION_CODE = "ro.miui.ui.version.code"
    private const val PROP_MIUI_VERSION_NAME = "ro.miui.ui.version.name"

    private const val MOCK_OS_VERSION_CODE = "4"
    private const val MOCK_OS_VERSION_NAME = "OS4.0"
    private const val MOCK_OS_VERSION_INCREMENTAL = "OS4.0.1.0"
    private const val MOCK_MIUI_VERSION_CODE = "15"
    private const val MOCK_MIUI_VERSION_NAME = "V15"

    private const val MOCK_OS_VERSION_CODE_INT = 4
    private const val MOCK_OS_VERSION_CODE_LONG = 4L
    private const val MOCK_MIUI_VERSION_CODE_INT = 15

    private const val AI_VERSION_CLASS = "com.xiaomi.taiyi.sdk.common.AIVersion"
    private const val DIALOG_HOST_CLASS = "com.mi.ime.dialog.DialogHostActivity"
    private const val MOCK_AI_SDK_NAME = "2.0.0-b2a69a6-260410-SNAPSHOT01"

    private val STRING_ARGS = arrayOf<Class<*>>(String::class.java)
    private val STRING_STRING_ARGS = arrayOf<Class<*>>(String::class.java, String::class.java)
    private val STRING_INT_ARGS = arrayOf<Class<*>>(String::class.java, Integer.TYPE)
    private val STRING_LONG_ARGS = arrayOf<Class<*>>(String::class.java, java.lang.Long.TYPE)

    fun install(module: XposedInterface, classLoader: ClassLoader) {
        hookSystemProperties(module)

        val versionGate = HostSymbols.clazz(HostSymbols.OS_VERSION_GATE)
            ?: if (TargetCompatibility.detect(classLoader) == TargetGeneration.LEGACY) {
                XposedUtils.findClass("z7.s0", classLoader)
            } else {
                null
            }
        if (versionGate != null) {
            patchVersionGate(module, versionGate)
        } else {
            XposedUtils.log(
                module,
                "$TAG OS version gate not located; relying on SystemProperties mock"
            )
        }

        hookAiVersion(module, classLoader)
        hookDialogHostActivity(module, classLoader)
    }

    private fun hookSystemProperties(module: XposedInterface) {
        try {
            val sysPropClass = Class.forName("android.os.SystemProperties")

            hookSystemProperty(module, sysPropClass, "get", STRING_STRING_ARGS) { chain ->
                val key = mockKey(chain)
                if (key == null) chain.proceed()
                else osVersionValue(key) ?: miuiValue(key, chain) ?: chain.proceed()
            }

            hookSystemProperty(module, sysPropClass, "get", STRING_ARGS) { chain ->
                val key = mockKey(chain)
                if (key == null) chain.proceed() else osVersionValue(key) ?: chain.proceed()
            }

            hookSystemProperty(module, sysPropClass, "getInt", STRING_INT_ARGS) { chain ->
                when (mockKey(chain)) {
                    null -> chain.proceed()
                    PROP_OS_VERSION_CODE -> MOCK_OS_VERSION_CODE_INT

                    PROP_MIUI_VERSION_CODE -> {
                        val orig = (chain.proceed() as? Number)?.toInt() ?: 0
                        if (orig <= 0) MOCK_MIUI_VERSION_CODE_INT else orig
                    }
                    else -> chain.proceed()
                }
            }

            hookSystemProperty(module, sysPropClass, "getLong", STRING_LONG_ARGS) { chain ->
                if (mockKey(chain) == PROP_OS_VERSION_CODE) {
                    MOCK_OS_VERSION_CODE_LONG
                } else {
                    chain.proceed()
                }
            }
        } catch (t: Throwable) {
            XposedUtils.logError(module, "$TAG Failed to hook SystemProperties", t)
        }
    }

    private fun hookSystemProperty(
        module: XposedInterface,
        clazz: Class<*>,
        name: String,
        parameterTypes: Array<Class<*>>,
        handler: (XposedInterface.Chain) -> Any?
    ) {
        val method = XposedUtils.findMethodExact(clazz, name, *parameterTypes) ?: return
        XposedUtils.hook(
            module, method, TAG, label = "$name/${parameterTypes.size}", handler = handler
        )
    }

    private fun mockKey(chain: XposedInterface.Chain): String? =
        (chain.getArg(0) as? String)?.takeIf { it.startsWith("ro.mi") }

    private fun osVersionValue(key: String): String? = when (key) {
        PROP_OS_VERSION_CODE -> MOCK_OS_VERSION_CODE
        PROP_OS_VERSION_NAME -> MOCK_OS_VERSION_NAME
        PROP_OS_VERSION_INCREMENTAL -> MOCK_OS_VERSION_INCREMENTAL
        else -> null
    }

    private fun miuiValue(key: String, chain: XposedInterface.Chain): String? = when (key) {
        PROP_MIUI_VERSION_CODE ->
            (chain.proceed() as? String)?.takeUnless { it.isEmpty() || it == "0" }
                ?: MOCK_MIUI_VERSION_CODE
        PROP_MIUI_VERSION_NAME ->
            (chain.proceed() as? String)?.takeUnless { it.isEmpty() || it == "unknown" }
                ?: MOCK_MIUI_VERSION_NAME
        else -> null
    }

    private fun patchVersionGate(module: XposedInterface, gateClass: Class<*>) {
        try {
            for (field in gateClass.declaredFields) {
                if (Modifier.isStatic(field.modifiers) && field.type == java.lang.Boolean.TYPE) {
                    field.isAccessible = true
                    field.setBoolean(null, false)
                }
            }
        } catch (t: Throwable) {
            XposedUtils.logError(module, "$TAG Failed to patch ${gateClass.name}", t)
        }
    }

    private fun hookAiVersion(module: XposedInterface, classLoader: ClassLoader) {
        val aiVersionClass = XposedUtils.findClass(AI_VERSION_CLASS, classLoader) ?: return

        hookAiVersionGetter(module, aiVersionClass, "isOS4Service") { true }
        hookAiVersionGetter(module, aiVersionClass, "isServiceSupport") { true }

        hookAiVersionGetter(module, aiVersionClass, "SERVICE_SDK_INT") { chain ->
            val orig = (chain.proceed() as? Number)?.toInt() ?: -1
            if (orig < 200) 200 else orig
        }

        hookAiVersionGetter(module, aiVersionClass, "SERVICE_SDK_NAME") { chain ->
            (chain.proceed() as? String)?.takeIf { it.isNotBlank() } ?: MOCK_AI_SDK_NAME
        }
    }

    private fun hookAiVersionGetter(
        module: XposedInterface,
        aiVersionClass: Class<*>,
        name: String,
        handler: (XposedInterface.Chain) -> Any?
    ) {
        val target = XposedUtils.findMethodExact(aiVersionClass, name, Context::class.java) ?: return
        XposedUtils.hook(
            module, target, TAG, label = "AIVersion.$name(Context)", handler = handler
        )
    }

    private fun hookDialogHostActivity(module: XposedInterface, classLoader: ClassLoader) {
        val dialogHostClass = XposedUtils.findClass(DIALOG_HOST_CLASS, classLoader) ?: return
        val methodOnCreate = XposedUtils.findMethodExact(dialogHostClass, "onCreate", Bundle::class.java)
            ?: return
        XposedUtils.hook(
            module, methodOnCreate, TAG, label = "DialogHostActivity.onCreate(Bundle)"
        ) { chain ->
            val activity = chain.getThisObject() as? Activity
            if ("OS_VERSION_UNSUPPORTED" == activity?.intent?.getStringExtra("dialog_type")) {
                activity?.finish()
                null
            } else {
                chain.proceed()
            }
        }
    }
}
