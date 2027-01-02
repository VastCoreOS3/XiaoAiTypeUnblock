package io.type.pure.hooks

import io.github.libxposed.api.XposedInterface
import io.type.pure.util.XposedUtils

object TelemetryBlockHook {
    private const val TAG = "[Telemetry]"

    private const val ONETRACK_CLASS = "com.xiaomi.onetrack.OneTrack"

    fun install(module: XposedInterface, classLoader: ClassLoader) {
        val oneTrackClass = XposedUtils.findClass(ONETRACK_CLASS, classLoader)
        if (oneTrackClass == null) {
            XposedUtils.log(module, "$TAG $ONETRACK_CLASS not present; skipping")
            return
        }

        val isDisable = XposedUtils.findMethodExact(oneTrackClass, "isDisable")
        if (isDisable == null) {
            XposedUtils.logWarn(module, "$TAG OneTrack.isDisable() not found")
            return
        }

        XposedUtils.hook(module, isDisable, TAG, label = "OneTrack.isDisable() -> true") { true }
    }
}
