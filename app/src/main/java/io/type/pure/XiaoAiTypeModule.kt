package io.type.pure

import android.os.Build
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import io.type.pure.compat.HostSymbols
import io.type.pure.compat.TargetCompatibility
import io.type.pure.hooks.AiAbilityUnlockHook
import io.type.pure.hooks.AiSafetyHook
import io.type.pure.hooks.CloudBlacklistHook
import io.type.pure.hooks.CrossProcessImeAccessHook
import io.type.pure.hooks.FullscreenUnlockHook
import io.type.pure.hooks.HyperOsVersionHook
import io.type.pure.hooks.TelemetryBlockHook
import io.type.pure.hooks.VoiceModerationHook
import io.type.pure.util.XposedUtils
import java.io.File

class XiaoAiTypeModule : XposedModule() {
    companion object {
        const val TARGET_PACKAGE = "com.xiaomi.type"

        private const val SYSTEM_SERVER = "system"
        private const val SYSTEM_SERVER_ALIAS = "android"

        private val HOST_HOOKS: List<Pair<String, (XposedInterface, ClassLoader) -> Unit>> = listOf(
            "HyperOsVersionHook" to HyperOsVersionHook::install,
            "AiSafetyHook" to AiSafetyHook::install,
            "AiAbilityUnlockHook" to AiAbilityUnlockHook::install,
            "TelemetryBlockHook" to TelemetryBlockHook::install,
            "VoiceModerationHook" to VoiceModerationHook::install,
            "CloudBlacklistHook" to CloudBlacklistHook::install,
            "FullscreenUnlockHook" to FullscreenUnlockHook::install
        )
    }

    private val installedPackages = HashSet<Pair<String, ClassLoader>>()

    override fun onPackageLoaded(param: XposedModuleInterface.PackageLoadedParam) {
        registerPackage(param, param.defaultClassLoader)
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) registerPackage(param, param.classLoader)
    }

    @Synchronized
    private fun registerPackage(param: XposedModuleInterface.PackageLoadedParam, loader: ClassLoader) {
        val name = param.packageName
        if (name != TARGET_PACKAGE && name != SYSTEM_SERVER && name != SYSTEM_SERVER_ALIAS) return
        if (!installedPackages.add(name to loader)) return
        val info = param.applicationInfo
        when (name) {
            SYSTEM_SERVER, SYSTEM_SERVER_ALIAS -> installSystemServer(name, loader, param.isFirstPackage)
            else -> installHost(loader, name, info.sourceDir, info.deviceProtectedDataDir, param.isFirstPackage)
        }
    }

    private fun installHost(loader: ClassLoader, name: String, apk: String, dataDir: String, first: Boolean) {
        XposedUtils.log(
            this,
            "XiaoAiTypeUnblock on $name (first=$first) / $frameworkName $frameworkVersion" +
                " API $apiVersion / profile ${TargetCompatibility.detect(loader).name}"
        )
        initHostSymbols(loader, apk, dataDir)
        for ((hookName, installer) in HOST_HOOKS) {
            try {
                installer(this, loader)
            } catch (t: Throwable) {
                XposedUtils.logError(this, "Error installing $hookName", t)
            }
        }
    }

    private fun installSystemServer(name: String, loader: ClassLoader, first: Boolean) {
        XposedUtils.log(
            this,
            "XiaoAiTypeUnblock on $name (first=$first) / $frameworkName $frameworkVersion"
        )
        try {
            CrossProcessImeAccessHook.installSystemServer(this, loader)
        } catch (t: Throwable) {
            XposedUtils.logError(this, "Error installing the system-server IME access hook", t)
        }
    }

    private fun initHostSymbols(loader: ClassLoader, apk: String, dataDir: String) {
        try {
            val summary = HostSymbols.init(
                loader,
                apk,
                File(dataDir, "cache/xatype-symbols.json"),
                XposedUtils.moduleStamp(this)
            )
            XposedUtils.log(this, "Host symbols: $summary")
        } catch (t: Throwable) {
            XposedUtils.logError(this, "Error resolving host symbols", t)
        }
    }
}
