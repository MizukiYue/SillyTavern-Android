package com.printyuhuan.sillytavern

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

object RuntimeInstaller {
    private const val CODE_ZIP = "sillytavern-code.zip"
    private const val MODULES_ZIP = "sillytavern-modules.zip"
    private const val VERSION_JSON = "runtime-version.json"

    @Synchronized
    fun ensureInstalled(
        context: Context,
        force: Boolean = false,
        progress: (String) -> Unit = {},
    ) {
        val appContext = context.applicationContext
        val baseDir = RuntimePaths.baseDir(appContext)
        val runtimeDir = RuntimePaths.runtimeDir(appContext)
        val dataDir = RuntimePaths.dataDir(appContext)

        baseDir.mkdirs()
        dataDir.mkdirs()

        val runtimeReady = File(runtimeDir, "server.js").isFile &&
            File(runtimeDir, "node_modules").isDirectory

        if (force || !runtimeReady) {
            progress("Preparing SillyTavern runtime")
            if (runtimeDir.exists()) {
                runtimeDir.deleteRecursively()
            }
            runtimeDir.mkdirs()

            progress("Unpacking SillyTavern code")
            unzipAsset(appContext, CODE_ZIP, runtimeDir)

            progress("Unpacking node_modules")
            unzipAsset(appContext, MODULES_ZIP, runtimeDir)

            copyVersion(appContext)
        }

        if (!RuntimePaths.configFile(appContext).exists()) {
            progress("Creating default config")
            ConfigStore.writeDefault(appContext)
        }
    }

    fun repair(context: Context, progress: (String) -> Unit = {}) {
        ensureInstalled(context, force = true, progress = progress)
    }

    private fun unzipAsset(context: Context, assetName: String, targetDir: File) {
        val canonicalTarget = targetDir.canonicalFile
        context.assets.open(assetName).use { assetStream ->
            ZipInputStream(BufferedInputStream(assetStream)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val outFile = File(canonicalTarget, entry.name).canonicalFile
                    if (!outFile.path.startsWith(canonicalTarget.path + File.separator)) {
                        throw IOException("Blocked unsafe zip entry: ${entry.name}")
                    }

                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(outFile)).use { output ->
                            zip.copyTo(output)
                        }
                    }
                    zip.closeEntry()
                }
            }
        }
    }

    private fun copyVersion(context: Context) {
        val versionFile = RuntimePaths.versionFile(context)
        try {
            context.assets.open(VERSION_JSON).use { input ->
                versionFile.outputStream().use { output -> input.copyTo(output) }
            }
        } catch (_: IOException) {
            versionFile.writeText("""{"version":"unknown"}""")
        }
    }
}
