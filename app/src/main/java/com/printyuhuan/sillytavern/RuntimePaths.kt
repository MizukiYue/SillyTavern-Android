package com.printyuhuan.sillytavern

import android.content.Context
import java.io.File

object RuntimePaths {
    fun baseDir(context: Context): File = File(context.filesDir, "st")
    fun runtimeDir(context: Context): File = File(baseDir(context), "runtime")
    fun dataDir(context: Context): File = File(baseDir(context), "data")
    fun configFile(context: Context): File = File(baseDir(context), "config.yaml")
    fun versionFile(context: Context): File = File(baseDir(context), "version.json")
    fun logFile(context: Context): File = File(baseDir(context), "node.log")
    fun url(context: Context): String = "http://127.0.0.1:${ConfigStore.readPort(context)}"
}
