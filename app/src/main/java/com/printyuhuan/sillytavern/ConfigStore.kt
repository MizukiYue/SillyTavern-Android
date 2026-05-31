package com.printyuhuan.sillytavern

import android.content.Context
import java.io.File

data class CommonConfig(
    val port: Int,
    val listen: Boolean,
    val whitelistMode: Boolean,
    val basicAuthMode: Boolean,
    val basicAuthUser: String,
    val basicAuthPassword: String,
)

object ConfigStore {
    private const val DEFAULT_PORT = 8000

    fun ensureConfig(context: Context) {
        val baseDir = RuntimePaths.baseDir(context)
        baseDir.mkdirs()
        RuntimePaths.dataDir(context).mkdirs()
        if (!RuntimePaths.configFile(context).exists()) {
            writeDefault(context)
        } else {
            ensureAndroidPerformanceDefaults(context)
        }
    }

    fun readRaw(context: Context): String {
        ensureConfig(context)
        return RuntimePaths.configFile(context).readText()
    }

    fun writeRaw(context: Context, text: String) {
        validate(text)
        RuntimePaths.configFile(context).writeText(text)
    }

    fun writeDefault(context: Context) {
        val dataPath = yamlQuote(RuntimePaths.dataDir(context).absolutePath)
        RuntimePaths.configFile(context).writeText(
            """
            dataRoot: $dataPath
            listen: false
            listenAddress:
              ipv4: 127.0.0.1
              ipv6: '[::1]'
            protocol:
              ipv4: true
              ipv6: false
            port: $DEFAULT_PORT
            ssl:
              enabled: false
            whitelistMode: true
            basicAuthMode: false
            basicAuthUser:
              username: "user"
              password: "password"
            browserLaunch:
              enabled: false
              hostname: 127.0.0.1
              port: -1
              avoidLocalhost: true
            performance:
              lazyLoadCharacters: true
              memoryCacheCapacity: "0"
              useDiskCache: true
              characterListConcurrency: 4
              requestBodyLimit: "20mb"
              uploadFieldSizeLimit: "20mb"
            """.trimIndent() + "\n",
        )
    }

    private fun ensureAndroidPerformanceDefaults(context: Context) {
        var raw = RuntimePaths.configFile(context).readText()
        val original = raw
        raw = ensureNestedScalar(raw, "performance", "lazyLoadCharacters", "true")
        raw = ensureNestedScalar(raw, "performance", "memoryCacheCapacity", yamlQuote("0"))
        raw = ensureNestedScalar(raw, "performance", "useDiskCache", "true")
        raw = ensureNestedScalar(raw, "performance", "characterListConcurrency", "4")
        raw = ensureNestedScalar(raw, "performance", "requestBodyLimit", yamlQuote("20mb"))
        raw = ensureNestedScalar(raw, "performance", "uploadFieldSizeLimit", yamlQuote("20mb"))
        if (raw != original) {
            writeRaw(context, raw)
        }
    }

    fun readPort(context: Context): Int {
        val file = RuntimePaths.configFile(context)
        if (!file.exists()) return DEFAULT_PORT
        val match = Regex("""(?m)^port:\s*(\d+)\s*$""").find(file.readText())
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: DEFAULT_PORT
    }

    fun readCommon(context: Context): CommonConfig {
        val raw = readRaw(context)
        return CommonConfig(
            port = Regex("""(?m)^port:\s*(\d+)\s*$""").find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: DEFAULT_PORT,
            listen = Regex("""(?m)^listen:\s*(true|false)\s*$""").find(raw)?.groupValues?.get(1)?.toBooleanStrictOrNull() ?: false,
            whitelistMode = Regex("""(?m)^whitelistMode:\s*(true|false)\s*$""").find(raw)?.groupValues?.get(1)?.toBooleanStrictOrNull() ?: true,
            basicAuthMode = Regex("""(?m)^basicAuthMode:\s*(true|false)\s*$""").find(raw)?.groupValues?.get(1)?.toBooleanStrictOrNull() ?: false,
            basicAuthUser = readNestedScalar(raw, "basicAuthUser", "username") ?: "user",
            basicAuthPassword = readNestedScalar(raw, "basicAuthUser", "password") ?: "password",
        )
    }

    fun saveCommon(context: Context, config: CommonConfig) {
        require(config.port in 1024..65535) { "Port must be between 1024 and 65535" }
        var raw = readRaw(context)
        raw = setTopLevelScalar(raw, "dataRoot", yamlQuote(RuntimePaths.dataDir(context).absolutePath))
        raw = setTopLevelScalar(raw, "listen", config.listen.toString())
        raw = setTopLevelScalar(raw, "port", config.port.toString())
        raw = setTopLevelScalar(raw, "whitelistMode", config.whitelistMode.toString())
        raw = setTopLevelScalar(raw, "basicAuthMode", config.basicAuthMode.toString())
        raw = setNestedScalar(raw, "listenAddress", "ipv4", if (config.listen) "0.0.0.0" else "127.0.0.1")
        raw = setNestedScalar(raw, "listenAddress", "ipv6", if (config.listen) "'[::]'" else "'[::1]'")
        raw = setNestedScalar(raw, "ssl", "enabled", "false")
        raw = setNestedScalar(raw, "browserLaunch", "enabled", "false")
        raw = setNestedScalar(raw, "basicAuthUser", "username", yamlQuote(config.basicAuthUser))
        raw = setNestedScalar(raw, "basicAuthUser", "password", yamlQuote(config.basicAuthPassword))
        writeRaw(context, raw)
    }

    fun validate(text: String) {
        require(text.isNotBlank()) { "config.yaml cannot be empty" }
        require(!text.contains('\t')) { "YAML indentation must use spaces, not tabs" }
        val port = Regex("""(?m)^port:\s*(\d+)\s*$""").find(text)?.groupValues?.get(1)?.toIntOrNull()
            ?: throw IllegalArgumentException("config.yaml must contain a numeric top-level port")
        require(port in 1024..65535) { "Port must be between 1024 and 65535" }
    }

    private fun readNestedScalar(text: String, parent: String, child: String): String? {
        val lines = text.lines()
        val start = lines.indexOfFirst { it.trim() == "$parent:" && !it.startsWith(" ") }
        if (start < 0) return null
        for (index in start + 1 until lines.size) {
            val line = lines[index]
            if (line.isNotBlank() && !line.startsWith(" ")) break
            val trimmed = line.trim()
            if (trimmed.startsWith("$child:")) {
                return trimmed.substringAfter(":").trim().trim('"').trim('\'')
            }
        }
        return null
    }

    private fun setTopLevelScalar(text: String, key: String, value: String): String {
        val regex = Regex("""(?m)^${Regex.escape(key)}:\s*.*$""")
        return if (regex.containsMatchIn(text)) {
            regex.replaceFirst(text, "$key: $value")
        } else {
            text.trimEnd() + "\n$key: $value\n"
        }
    }

    private fun setNestedScalar(text: String, parent: String, child: String, value: String): String {
        val lines = text.lines().toMutableList()
        var start = lines.indexOfFirst { it.trim() == "$parent:" && !it.startsWith(" ") }
        if (start < 0) {
            lines.add("$parent:")
            lines.add("  $child: $value")
            return lines.joinToString("\n").trimEnd() + "\n"
        }

        var end = lines.size
        for (index in start + 1 until lines.size) {
            if (lines[index].isNotBlank() && !lines[index].startsWith(" ")) {
                end = index
                break
            }
        }

        for (index in start + 1 until end) {
            if (lines[index].trimStart().startsWith("$child:")) {
                lines[index] = "  $child: $value"
                return lines.joinToString("\n").trimEnd() + "\n"
            }
        }

        lines.add(start + 1, "  $child: $value")
        return lines.joinToString("\n").trimEnd() + "\n"
    }

    private fun ensureNestedScalar(text: String, parent: String, child: String, value: String): String {
        return if (readNestedScalar(text, parent, child) == null) {
            setNestedScalar(text, parent, child, value)
        } else {
            text
        }
    }

    private fun yamlQuote(value: String): String {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }
}
