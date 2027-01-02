package io.type.pure.compat

object HostSymbols : SymbolTable(28, HostFingerprints::resolve) {
    const val AI_SAFETY_PARSERS = "aiSafety.parsers"
    const val VOICE_MODERATION = "voice.moderation"
    const val ASR_ERROR_MAPPER = "asr.errorMapper"
    const val ASR_ERROR_CALLBACK = "asr.errorCallback"
    const val OS_VERSION_GATE = "os.versionGate"
    const val CLOUD_BLACKLIST = "cloud.blacklistAttach"

    override val keys = listOf(
        AI_SAFETY_PARSERS, VOICE_MODERATION, ASR_ERROR_MAPPER, ASR_ERROR_CALLBACK,
        OS_VERSION_GATE, CLOUD_BLACKLIST
    )

    override fun validateCounts(key: String, values: List<String>): Boolean = when {
        key == AI_SAFETY_PARSERS -> values.size >= 2
        else -> values.size == 1
    }
}
