package com.fm.runnermanager.adapters

import android.content.Context
import android.os.Build
import com.fm.runnermanager.runnercore.RuntimeInspection
import com.fm.runnermanager.runnercore.RuntimeLayoutProbe
import java.io.File

/**
 * Read-only Android adapter for the FM runtime layout.
 *
 * This adapter does not download, extract, modify, or execute anything.
 * Until FM's signed-manifest verifier and staged installer are implemented,
 * integrityVerified is intentionally false so RunnerStartGate remains closed.
 */
class AndroidRuntimeInspector(context: Context) {
    private val appContext = context.applicationContext

    fun inspect(): RuntimeInspection = RuntimeLayoutProbe.inspect(
        runtimeDir = File(appContext.filesDir, "runner-runtime"),
        nativeLibraryDir = File(appContext.applicationInfo.nativeLibraryDir),
        supportedAbis = Build.SUPPORTED_ABIS.toList(),
        integrityVerified = false,
    )
}
