package io.type.pure.hooks

import android.content.Context
import android.provider.Settings
import io.github.libxposed.api.XposedInterface
import io.type.pure.util.XposedUtils

object CrossProcessImeAccessHook {
    private const val TAG = "[Ime Access]"

    private const val SERVICE_CLASS = "com.android.server.inputmethod.InputMethodManagerServiceImpl"

    fun installSystemServer(module: XposedInterface, classLoader: ClassLoader) {
        val clazz = XposedUtils.findClass(SERVICE_CLASS, classLoader)
        if (clazz == null) {
            XposedUtils.logWarn(module, "$TAG $SERVICE_CLASS not found; skipping")
            return
        }
        val method = XposedUtils.findMethodExact(
            clazz, "isCallingBetweenCustomIME", Context::class.java, Integer.TYPE
        )
        if (method == null) {
            XposedUtils.logWarn(module, "$TAG isCallingBetweenCustomIME(Context, int) not found")
            return
        }
        XposedUtils.hook(module, method, TAG) { chain -> onCustomImeCheck(chain) }
    }

    private fun onCustomImeCheck(chain: XposedInterface.Chain): Any? {
        val result = chain.proceed()
        if (result == true) return result
        val context = chain.getArg(0) as? Context ?: return result
        val uid = (chain.getArg(1) as? Number)?.toInt() ?: return result
        return if (callsFromCurrentIme(context, uid)) true else result
    }

    private fun callsFromCurrentIme(context: Context, uid: Int): Boolean {
        val current = currentImePackage(context) ?: return false
        val packages = runCatching { context.packageManager.getPackagesForUid(uid) }.getOrNull()
            ?: return false
        return packages.contains(current)
    }

    private fun currentImePackage(context: Context): String? =
        runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull()?.substringBefore('/')?.takeIf { it.isNotEmpty() }
}
