package com.jg.hub.core

data class CompatibilityResult(
    val compatible: Boolean?,
    val sdkMessage: String,
    val abiMessage: String
)

object ApkCompatibility {
    fun evaluate(
        minSdk: Int,
        nativeAbis: List<String>,
        deviceApi: Int,
        supportedAbis: List<String>
    ): CompatibilityResult {
        val sdkCompatible = when {
            minSdk < 0 -> null
            minSdk > deviceApi -> false
            else -> true
        }
        val abiCompatible = when {
            nativeAbis.isEmpty() -> true
            supportedAbis.isEmpty() -> null
            else -> nativeAbis.any { it in supportedAbis }
        }
        val sdkMessage = when (sdkCompatible) {
            true -> "SDK: compatible (requiere API $minSdk; dispositivo API $deviceApi)."
            false -> "SDK: incompatible (requiere API $minSdk; dispositivo API $deviceApi)."
            null -> "SDK: no verificable."
        }
        val abiMessage = when (abiCompatible) {
            true -> if (nativeAbis.isEmpty()) {
                "ABI: sin bibliotecas nativas; no se detecta restricción ABI."
            } else {
                "ABI: compatible; coincide al menos una arquitectura."
            }
            false -> "ABI: incompatible; no coincide ninguna arquitectura nativa."
            null -> "ABI: no verificable."
        }
        val overall = when {
            sdkCompatible == false || abiCompatible == false -> false
            sdkCompatible == null || abiCompatible == null -> null
            else -> true
        }
        return CompatibilityResult(overall, sdkMessage, abiMessage)
    }
}

object AdbCommandBuilder {
    private val packagePattern = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")
    private val ipv4Pattern = Regex("^(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}$")

    fun endpoint(ip: String, port: String): String? {
        val cleanIp = ip.trim()
        val cleanPort = port.trim().toIntOrNull() ?: return null
        if (!ipv4Pattern.matches(cleanIp) || cleanPort !in 1..65535) return null
        return "$cleanIp:$cleanPort"
    }

    fun packageName(value: String): String? {
        val clean = value.trim()
        return clean.takeIf { packagePattern.matches(it) }
    }
}

object ApkAbiParser {
    private val supportedAbis = setOf(
        "armeabi",
        "armeabi-v7a",
        "arm64-v8a",
        "x86",
        "x86_64",
        "mips",
        "mips64",
        "riscv64"
    )
    private val nativeLibraryPath = Regex("^lib/([^/]+)/[^/]+\\.so$")

    fun parse(entryNames: Iterable<String>): Set<String> =
        entryNames.mapNotNull { entry ->
            val match = nativeLibraryPath.matchEntire(entry) ?: return@mapNotNull null
            match.groupValues[1].takeIf { it in supportedAbis }
        }.toSet()
}
