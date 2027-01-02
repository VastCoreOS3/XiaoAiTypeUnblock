package io.type.pure.compat

import java.io.File
import java.lang.reflect.AccessibleObject
import java.lang.reflect.Method
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.wrap.DexClass
import org.luckypray.dexkit.wrap.DexField
import org.luckypray.dexkit.wrap.DexMethod

class FingerprintResult(
    val resolved: Map<String, List<String>>,
    val missing: Map<String, String>,
    val retryable: Set<String> = emptySet()
)

internal class FingerprintMiss(message: String) : Exception(message)

internal fun <T> single(candidates: Collection<T>, what: String): T =
    candidates.singleOrNull() ?: throw FingerprintMiss("$what: ${candidates.size} candidates")

internal class FingerprintCollector {
    private val resolved = LinkedHashMap<String, List<String>>()
    private val missing = LinkedHashMap<String, String>()
    private val retryable = LinkedHashSet<String>()

    fun put(key: String, block: () -> List<String>) {
        try {
            resolved[key] = block()
        } catch (t: Throwable) {
            missing[key] = (t as? FingerprintMiss)?.message ?: t.toString()
            if (t !is FingerprintMiss) retryable.add(key)
        }
    }

    fun result() = FingerprintResult(resolved, missing, retryable)
}

abstract class SymbolTable(

    private val schema: Int,
    private val scan: (DexKitBridge, ClassLoader) -> FingerprintResult
) {
    abstract val keys: List<String>

    @Volatile private var classLoader: ClassLoader? = null
    @Volatile private var symbols: Map<String, List<String>> = emptyMap()
    @Volatile private var activeCache: File? = null

    @Volatile private var missing: Map<String, String> = emptyMap()

    @Synchronized
    fun init(
        loader: ClassLoader,
        apkPath: String?,
        cacheFile: File?,
        moduleStamp: String
    ): String {
        classLoader = loader
        activeCache = cacheFile
        val cacheKey = apkPath?.let {
            val apk = File(it)
            ApkFingerprint.of(apk)?.let { fingerprint ->
                "$moduleStamp/$schema/zip-v2/${apk.length()}/${apk.lastModified()}/$fingerprint"
            }
        }
        if (cacheKey != null) {
            readCache(cacheFile, cacheKey)?.let {
                symbols = it.resolved
                missing = it.missing
                return "fingerprints from cache: ${it.resolved.size} resolved" + describeMissing()
            }
        }

        val started = System.nanoTime()
        val result = try {
            val scanned = performScan(loader, apkPath)
            val invalid = scanned.resolved.filter { (name, values) -> name !in keys || !validateValues(name, values) }.keys
            val absent = keys.toSet() - scanned.resolved.keys - scanned.missing.keys
            FingerprintResult(scanned.resolved - invalid,
                scanned.missing + (invalid + absent).associateWith { "Resolved symbols failed validation; retry next launch" },
                scanned.retryable + invalid + absent)
        } catch (t: Throwable) {
            symbols = emptyMap()
            missing = keys.associateWith { t.toString() }
            cacheFile?.delete()
            return "fingerprint scan unavailable: $t"
        }
        symbols = result.resolved
        missing = result.missing

        if (cacheKey != null && result.retryable.isEmpty()) writeCache(cacheFile, cacheKey, result)
        else cacheFile?.delete()
        val elapsed = (System.nanoTime() - started) / 1_000_000
        return "fingerprint scan ${elapsed}ms: ${result.resolved.size} resolved" + describeMissing()
    }

    private fun performScan(loader: ClassLoader, apkPath: String?): FingerprintResult {
        System.loadLibrary("dexkit")
        val bridge = apkPath?.let { DexKitBridge.create(it) } ?: DexKitBridge.create(loader, false)
        return bridge.use { scan(it, loader) }
    }

    private fun describeMissing(): String =
        if (missing.isEmpty()) "" else "; missing: " + missing.entries.joinToString { "${it.key} (${it.value})" }

    private fun isMethodDescriptor(descriptor: String): Boolean =
        descriptor.startsWith('L') && "->" in descriptor && '(' in descriptor

    fun clazz(key: String): Class<*>? =
        symbols[key]?.singleOrNull()?.takeIf { it.startsWith('L') && "->" !in it }?.let {
            runCatching { DexClass(it).getInstance(loader()) }.getOrElse { failure ->
                invalidate(key, failure)
                null
            }
        }

    fun method(key: String): Method? =
        symbols[key]?.singleOrNull()?.takeIf { isMethodDescriptor(it) }
            ?.let { first(key) { _ -> DexMethod(it).getMethodInstance(loader()) } }

    fun methods(key: String): List<Method> =
        symbols[key].orEmpty().filter { isMethodDescriptor(it) }.mapNotNull { descriptor ->
            runCatching { DexMethod(descriptor).getMethodInstance(loader()).apply { isAccessible = true } }
                .getOrElse { failure -> invalidate(key, failure); null }
        }

    private fun loader() = checkNotNull(classLoader)

    private fun <T : AccessibleObject> first(key: String, block: (String) -> T): T? =
        symbols[key]?.singleOrNull()?.let { descriptor ->
            runCatching { block(descriptor).apply { isAccessible = true } }
                .getOrElse { failure -> invalidate(key, failure); null }
        }

    @Synchronized
    fun markUnavailable(key: String, failure: Throwable) {
        missing = missing + (key to failure.toString())
    }

    @Synchronized
    private fun invalidate(key: String, failure: Throwable) {
        symbols = symbols - key
        markUnavailable(key, failure)
        activeCache?.delete()
    }

    protected open fun validateCounts(key: String, values: List<String>): Boolean = values.isNotEmpty()

    protected open fun validateValues(key: String, values: List<String>): Boolean =
        validateCounts(key, values) && values.all { descriptor ->
            runCatching {
                when {
                    "->" !in descriptor -> DexClass(descriptor).getInstance(loader())
                    '(' in descriptor -> DexMethod(descriptor).getMethodInstance(loader()).apply { isAccessible = true }
                    else -> DexField(descriptor).getFieldInstance(loader()).apply { isAccessible = true }
                }
            }.isSuccess
        }

    private fun readCache(file: File?, key: String): FingerprintResult? = runCatching {
        if (file == null || !file.isFile) return null
        val json = JSONObject(file.readText())
        if (json.getString("key") != key) return null
        val entries = json.getJSONObject("symbols")
        val resolved = entries.keys().asSequence().associateWith { name ->
            val values = entries.getJSONArray(name)
            List(values.length()) { values.getString(it) }
        }
        val misses = json.optJSONObject("missing")
        val missing = misses?.keys()?.asSequence()?.associateWith { misses.getString(it) }.orEmpty()

        if (resolved.keys + missing.keys != keys.toSet()) return null
        if (resolved.any { (name, values) -> !validateCounts(name, values) }) return null
        FingerprintResult(resolved, missing)
    }.getOrNull()

    private fun writeCache(file: File?, key: String, result: FingerprintResult) {
        if (file == null) return
        val temp = File(file.parentFile, "${file.name}.${UUID.randomUUID()}.tmp")
        runCatching {
            val entries = JSONObject()
            result.resolved.forEach { (name, values) -> entries.put(name, JSONArray(values)) }
            val misses = JSONObject()
            result.missing.forEach { (name, reason) -> misses.put(name, reason) }
            file.parentFile?.mkdirs()

            temp.writeText(
                JSONObject().put("key", key).put("symbols", entries).put("missing", misses).toString()
            )
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }
        temp.delete()
    }
}
