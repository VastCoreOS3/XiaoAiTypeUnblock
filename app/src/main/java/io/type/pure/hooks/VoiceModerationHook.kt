package io.type.pure.hooks

import android.content.Context
import android.os.Bundle
import io.github.libxposed.api.XposedInterface
import io.type.pure.compat.HostSymbols
import io.type.pure.compat.TargetCompatibility
import io.type.pure.compat.TargetGeneration
import io.type.pure.util.XposedUtils
import java.lang.reflect.Method

object VoiceModerationHook {
    private const val TAG = "[Voice Moderation]"

    private const val CONTENT_MODERATION = "CONTENT_MODERATION"
    private const val CONTENT_MODERATION_CODE = 30002
    private const val UNKNOWN_ERROR_CODE = -1

    fun install(module: XposedInterface, classLoader: ClassLoader) {
        hookErrorNotice(module, classLoader)
        hookErrorMapper(module, classLoader)
        hookAsrCallback(module, classLoader)
    }

    private fun hookErrorNotice(module: XposedInterface, classLoader: ClassLoader) {
        val resourceLookup = TargetCompatibility.detect(classLoader) == TargetGeneration.V21788
        val executable = HostSymbols.method(HostSymbols.VOICE_MODERATION)
            ?: if (resourceLookup) null else legacyMiclawMethod(classLoader)
        if (executable == null) {
            XposedUtils.logWarn(module, "$TAG Compatible voice notice entry not found")
            return
        }

        XposedUtils.hook(module, executable, TAG) { chain ->
            if (CONTENT_MODERATION == chain.getArg(if (resourceLookup) 0 else 2) as? String) {
                null
            } else {
                chain.proceed()
            }
        }
    }

    private fun legacyMiclawMethod(classLoader: ClassLoader): Method? {
        val clazz = TargetCompatibility.voiceModerationClassName(classLoader)
            ?.let { XposedUtils.findClass(it, classLoader) } ?: return null
        return (listOfNotNull(TargetCompatibility.voiceModerationMethodName(classLoader)) + listOf("f", "g"))
            .firstNotNullOfOrNull { methodName ->
                XposedUtils.findMethodExact(
                    clazz, methodName, Context::class.java, String::class.java, String::class.java
                )
            }
    }

    private fun hookErrorMapper(module: XposedInterface, classLoader: ClassLoader) {
        val mapper = HostSymbols.method(HostSymbols.ASR_ERROR_MAPPER)
            ?: legacyMapperMethod(classLoader)
            ?: return

        XposedUtils.hook(module, mapper, TAG) { chain ->
            if ((chain.getArg(0) as? Number)?.toInt() != CONTENT_MODERATION_CODE) {
                chain.proceed()
            } else {
                chain.proceed(chain.args.toTypedArray().apply { this[0] = UNKNOWN_ERROR_CODE })
            }
        }
    }

    private fun legacyMapperMethod(classLoader: ClassLoader): Method? {
        val clazz = TargetCompatibility.asrManagerClassName(classLoader)
            ?.let { XposedUtils.findClass(it, classLoader) } ?: return null
        return when (TargetCompatibility.detect(classLoader)) {
            TargetGeneration.V21788 -> XposedUtils.findMethodExact(clazz, "l", Integer.TYPE)
            TargetGeneration.V21571 -> XposedUtils.findMethodExact(clazz, "k", Integer.TYPE)
            TargetGeneration.V21448 ->
                XposedUtils.findMethodExact(clazz, "n", Integer.TYPE, String::class.java)
            else -> XposedUtils.findMethodExact(clazz, "m", Integer.TYPE, String::class.java)
        }
    }

    private fun hookAsrCallback(module: XposedInterface, classLoader: ClassLoader) {
        val callback = HostSymbols.method(HostSymbols.ASR_ERROR_CALLBACK)
            ?: legacyCallbackMethod(classLoader)
            ?: return

        val argumentType = callback.parameterTypes.single()
        val intField = if (argumentType == Bundle::class.java) null
        else argumentType.declaredFields.singleOrNull { it.type == Integer.TYPE }
            ?.apply { isAccessible = true }
        if (argumentType != Bundle::class.java && intField == null) {
            XposedUtils.logWarn(
                module,
                "$TAG No int field on $argumentType; cannot read the ASR error code"
            )
            return
        }

        XposedUtils.hook(module, callback, TAG) { chain ->
            val argument = chain.getArg(0)
            val code = if (argument is Bundle) argument.getInt("code", UNKNOWN_ERROR_CODE)
            else intField?.let { it.getInt(argument) }
            if (code == CONTENT_MODERATION_CODE) null else chain.proceed()
        }
    }

    private fun legacyCallbackMethod(classLoader: ClassLoader): Method? {
        val clazz = TargetCompatibility.asrCallbackClassName(classLoader)
            ?.let { XposedUtils.findClass(it, classLoader) } ?: return null
        val methodName = TargetCompatibility.asrCallbackMethodName(classLoader)
        val errorClassName = TargetCompatibility.asrErrorClassName(classLoader)
            ?: return XposedUtils.findMethodExact(clazz, methodName, Bundle::class.java)
        val errorClass = XposedUtils.findClass(errorClassName, classLoader) ?: return null
        return XposedUtils.findMethodExact(clazz, methodName, errorClass)
    }
}
