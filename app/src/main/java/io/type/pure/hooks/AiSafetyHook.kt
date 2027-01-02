package io.type.pure.hooks

import io.github.libxposed.api.XposedInterface
import io.type.pure.compat.HostSymbols
import io.type.pure.compat.TargetCompatibility
import io.type.pure.util.XposedUtils
import java.lang.reflect.Method
import java.util.regex.Pattern

object AiSafetyHook {
    private const val TAG = "[AI Safety]"

    private val SAFETY_BLOCKED = Pattern.compile(
        """(\\*"safety_blocked\\*"\s*:\s*)true""",
        Pattern.CASE_INSENSITIVE
    )

    private const val SAFETY_BLOCKED_FALSE = "\$1false"

    private const val SAFETY_BLOCKED_KEY = "safety_blocked"

    private val SAFETY_PARSER_METHODS = listOf("h", "e", "f")

    private fun sanitizeJson(input: String?): String? {
        if (input == null || !input.contains(SAFETY_BLOCKED_KEY, ignoreCase = true)) return input
        return SAFETY_BLOCKED.matcher(input).replaceAll(SAFETY_BLOCKED_FALSE)
    }

    fun install(module: XposedInterface, classLoader: ClassLoader) {
        val parsers = HostSymbols.methods(HostSymbols.AI_SAFETY_PARSERS).ifEmpty {
            legacyParsers(classLoader)
        }
        var installedCount = 0

        parsers.forEach { method ->
            val handle = XposedUtils.hook(module, method, TAG) { chain ->
                val originalJson = chain.getArg(0) as? String
                val sanitized = sanitizeJson(originalJson)
                if (sanitized != originalJson) {
                    chain.proceed(arrayOf(sanitized))
                } else {
                    chain.proceed()
                }
            }
            if (handle != null) installedCount++
        }

        if (installedCount == 0) {
            XposedUtils.logWarn(module, "$TAG No compatible String parser methods found")
        }
    }

    private fun legacyParsers(classLoader: ClassLoader): List<Method> {
        val parserClass = TargetCompatibility.aiSafetyParserClassName(classLoader)
            ?.let { XposedUtils.findClass(it, classLoader) } ?: return emptyList()
        return SAFETY_PARSER_METHODS.mapNotNull { methodName ->
            XposedUtils.findMethodExact(parserClass, methodName, String::class.java)
        }
    }
}
