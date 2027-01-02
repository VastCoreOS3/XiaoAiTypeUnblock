package io.type.pure.compat

import java.util.WeakHashMap

enum class TargetGeneration {
    LEGACY,
    V209,
    V21053,
    V21448,
    V21571,
    V21788,
    UNKNOWN
}

object TargetCompatibility {
    private const val SERVICE_CLASS = "com.mi.ime.MiInputMethodService"

    private val detectedGenerations = WeakHashMap<ClassLoader, TargetGeneration>()

    fun voiceModerationClassName(classLoader: ClassLoader): String? =
        when (detect(classLoader)) {
            TargetGeneration.V21571 -> "v7.h"
            TargetGeneration.V21448 -> "u7.i"
            TargetGeneration.V21053 -> "z7.h"
            TargetGeneration.V209, TargetGeneration.LEGACY -> "a8.n"
            TargetGeneration.V21788, TargetGeneration.UNKNOWN -> null
        }

    fun asrManagerClassName(classLoader: ClassLoader): String? =
        when (detect(classLoader)) {
            TargetGeneration.V21788 -> "f75"
            TargetGeneration.V21571 -> "o8.h"
            TargetGeneration.V21448 -> "m8.g"
            TargetGeneration.V21053 -> "r8.f"
            TargetGeneration.V209, TargetGeneration.LEGACY -> "s8.f"
            TargetGeneration.UNKNOWN -> null
        }

    fun asrCallbackClassName(classLoader: ClassLoader): String? =
        when (detect(classLoader)) {
            TargetGeneration.V21788 -> "e75"
            TargetGeneration.V21571 -> "o8.g"
            TargetGeneration.V21448 -> "m8.e"
            TargetGeneration.V21053 -> "r8.d"
            TargetGeneration.V209, TargetGeneration.LEGACY -> "s8.d"
            TargetGeneration.UNKNOWN -> null
        }

    fun asrErrorClassName(classLoader: ClassLoader): String? =
        when (detect(classLoader)) {
            TargetGeneration.V21788 -> "lp"
            TargetGeneration.V21571 -> "oc.c"
            else -> null
        }

    fun asrCallbackMethodName(classLoader: ClassLoader): String =
        when (detect(classLoader)) {
            TargetGeneration.V21788, TargetGeneration.V21571 -> "c"
            else -> "e"
        }

    @Synchronized
    fun detect(classLoader: ClassLoader): TargetGeneration {
        detectedGenerations[classLoader]?.let { return it }

        val methods = runCatching {
            Class.forName(SERVICE_CLASS, false, classLoader).declaredMethods
                .filter { it.parameterCount == 0 }.map { it.name }.toSet()
        }.getOrDefault(emptySet())

        val generation = serviceGeneration(methods) ?: TargetGeneration.UNKNOWN
        detectedGenerations[classLoader] = generation
        return generation
    }

    fun aiSafetyParserClassName(classLoader: ClassLoader): String? =
        when (detect(classLoader)) {
            TargetGeneration.V21788 -> "x35"
            TargetGeneration.V21571 -> "lb.s"
            TargetGeneration.V21448 -> "jb.s"
            TargetGeneration.V21053 -> "eb.s"
            TargetGeneration.V209 -> "fb.t"
            TargetGeneration.LEGACY -> "fb.s"
            TargetGeneration.UNKNOWN -> null
        }

    fun voiceModerationMethodName(classLoader: ClassLoader): String? = when (detect(classLoader)) {
        TargetGeneration.V21448, TargetGeneration.V21571, TargetGeneration.V21788 -> "e"
        TargetGeneration.V21053, TargetGeneration.V209 -> "g"
        TargetGeneration.LEGACY -> "f"
        TargetGeneration.UNKNOWN -> null
    }

    internal fun serviceGeneration(methods: Set<String>): TargetGeneration? {
        val names = methods.map { it.substringBefore('$') }.toSet()
        val shortGetters = listOf("getServiceScope", "getCandidateManager", "getDecodingInfo", "getSmartReplyInputHost")
        return when {
            shortGetters.count { "$it\$app" in methods } >= 3 ||
                names.containsAll(listOf("getHotwordInjection", "getSpacePress", "getSpaceInputAvailable")) ->
                TargetGeneration.V21788
            names.containsAll(listOf("getFloatingShowCoordinator", "getFloatingShowHandler", "getCursorMonitoringFlags")) ->
                TargetGeneration.V21571
            names.containsAll(listOf("getKeyboardFormMemory", "getGameSceneDetector", "getSmallWindowDetector")) ->
                TargetGeneration.V21448

            "getImeWindowGeometryCoordinator" in names -> null
            names.containsAll(listOf("clearImeSelectionWriteMarker", "resolveVoiceResultReplacement")) ->
                TargetGeneration.V21053
            names.containsAll(listOf("getKeyboardNoticeController", "getLoggedHwEngineThisSession", "currentEnterIsSendAction")) ->
                TargetGeneration.V209
            else -> null
        }
    }
}
