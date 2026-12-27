package com.bluzi.babymonitor

import android.app.Application
import com.bluzi.babymonitor.data.Stores
import com.bluzi.babymonitor.log.Log
import com.bluzi.babymonitor.monitor.AndroidAlarmVolume
import com.bluzi.babymonitor.monitor.FullVolume

/**
 * Wires the pure [Log] facade to `android.util.Log` before anything else in the process runs
 * (the monitoring service lives in the same process). Everything logs under the single Android
 * tag "BabyMonitor" with the subsystem in the message — filter with `adb logcat -s BabyMonitor`.
 */
class BabyMonitorApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Log.install { level, tag, message, error ->
            val line = "[$tag] $message"
            when (level) {
                Log.Level.DEBUG -> android.util.Log.d(ANDROID_TAG, line)
                Log.Level.INFO -> android.util.Log.i(ANDROID_TAG, line)
                Log.Level.WARN ->
                    if (error != null) android.util.Log.w(ANDROID_TAG, line, error)
                    else android.util.Log.w(ANDROID_TAG, line)
                Log.Level.ERROR ->
                    if (error != null) android.util.Log.e(ANDROID_TAG, line, error)
                    else android.util.Log.e(ANDROID_TAG, line)
            }
        }
        Log.i("app", "process start")

        // LIVE-20: if the last process died while monitoring, the phone's alarm volume is still at
        // full. Put it back whatever this process was started for — a boot, say (BG-10), after which
        // nothing may be monitoring. If monitoring is about to resume, it raises it again itself.
        runCatching { FullVolume(AndroidAlarmVolume(this), Stores.app(this)).restore() }
            .onFailure { Log.w("app", "could not restore the alarm volume: ${it.message}") }
    }

    private companion object {
        const val ANDROID_TAG = "BabyMonitor"
    }
}
