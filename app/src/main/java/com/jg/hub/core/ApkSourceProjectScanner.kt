package com.jg.hub.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile

data class ApkSourceProjectReport(
    val buildFiles: List<String>,
    val manifestFiles: List<String>,
    val sourceFileCount: Int,
    val minSdkValues: List<String>,
    val compileSdkValues: List<String>,
    val targetSdkValues: List<String>,
    val namespaces: List<String>,
    val applicationIds: List<String>,
    val dependencies: List<String>,
    val detectedApiReferences: Map<String, Int>,
    val warnings: List<String>
)

object ApkSourceProjectScanner {
    private const val MAX_ENTRIES = 2500
    private const val MAX_ENTRY_BYTES = 2 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 24 * 1024 * 1024

    fun scan(archive: File): ApkSourceProjectReport {
        require(archive.isFile && archive.length() > 0L) { "El ZIP está vacío o no existe." }
        val buildFiles = mutableListOf<String>()
        val manifests = mutableListOf<String>()
        val minSdk = linkedSetOf<String>()
        val compileSdk = linkedSetOf<String>()
        val targetSdk = linkedSetOf<String>()
        val namespaces = linkedSetOf<String>()
        val applicationIds = linkedSetOf<String>()
        val dependencies = linkedSetOf<String>()
        val apiReferences = linkedMapOf<String, Int>()
        val warnings = mutableListOf<String>()
        var sourceCount = 0
        var totalBytes = 0

        ZipFile(archive).use { zip ->
            val entries = zip.entries()
            var entryCount = 0
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                entryCount++
                require(entryCount <= MAX_ENTRIES) { "El ZIP contiene demasiados archivos (límite $MAX_ENTRIES)." }
                if (entry.isDirectory) continue
                val name = entry.name.replace('\\\\', '/')
                val lower = name.lowercase()
                val isBuild = lower.endsWith("/build.gradle") || lower == "build.gradle" ||
                    lower.endsWith("/build.gradle.kts") || lower == "build.gradle.kts"
                val isManifest = lower.endsWith("androidmanifest.xml")
                val isSource = lower.endsWith(".kt") || lower.endsWith(".java")
                if (!isBuild && !isManifest && !isSource) continue
                if (entry.size > MAX_ENTRY_BYTES) {
                    warnings.add("Se omitió $name porque supera 2 MB.")
                    continue
                }
                val bytes = zip.getInputStream(entry).use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var read: Int
                    var local = 0
                    while (input.read(buffer).also { read = it } != -1) {
                        local += read
                        totalBytes += read
                        require(local <= MAX_ENTRY_BYTES) { "El archivo $name supera el límite de lectura." }
                        require(totalBytes <= MAX_TOTAL_BYTES) { "El análisis supera el límite total de 24 MB." }
                        output.write(buffer, 0, read)
                    }
                    output.toByteArray()
                }
                val content = bytes.toString(Charsets.UTF_8)
                if (isBuild) {
                    buildFiles.add(name)
                    capture(content, Regex("""\\bminSdk(?:Version)?\\s*(?:=\\s*)?(?:\\(\\s*)?(\\d+)"""), minSdk)
                    capture(content, Regex("""\\bcompileSdk(?:Version)?\\s*(?:=\\s*)?(\\d+)"""), compileSdk)
                    capture(content, Regex("""\\btargetSdk(?:Version)?\\s*(?:=\\s*)?(\\d+)"""), targetSdk)
                    capture(content, Regex("""\\bnamespace\\s*(?:=\\s*)?["']([^"']+)["']"""), namespaces)
                    capture(content, Regex("""\\bapplicationId\\s*(?:=\\s*)?["']([^"']+)["']"""), applicationIds)
                    Regex("""(?:implementation|api|compileOnly|runtimeOnly|kapt|ksp)\\s*(?:\\(\\s*)?["']([^"']+)["']""")
                        .findAll(content).forEach { dependencies.add(it.groupValues[1]) }
                }
                if (isManifest) {
                    manifests.add(name)
                    capture(content, Regex("""\\bpackage\\s*=\\s*["']([^"']+)["']"""), applicationIds)
                }
                if (isSource) {
                    sourceCount++
                    listOf(
                        "NotificationChannel" to Regex("""\\bNotificationChannel\\b"""),
                        "createNotificationChannel" to Regex("""\\bcreateNotificationChannel\\b"""),
                        "PictureInPictureParams" to Regex("""\\bPictureInPictureParams\\b"""),
                        "LocaleList" to Regex("""\\bLocaleList\\b""")
                    ).forEach { (label, pattern) ->
                        val count = pattern.findAll(content).count()
                        if (count > 0) apiReferences[label] = (apiReferences[label] ?: 0) + count
                    }
                }
            }
        }
        if (buildFiles.isEmpty()) warnings.add("No se encontró build.gradle ni build.gradle.kts. Comprueba que el ZIP contiene el proyecto Android y no solo una carpeta de APK.")
        if (manifests.isEmpty()) warnings.add("No se encontró AndroidManifest.xml.")
        if (minSdk.isEmpty()) warnings.add("No se pudo leer minSdk de forma estática; puede estar definido mediante variables o catálogos.")
        if (dependencies.isEmpty()) warnings.add("No se detectaron dependencias con coordenadas literales.")
        return ApkSourceProjectReport(
            buildFiles = buildFiles.sorted(),
            manifestFiles = manifests.sorted(),
            sourceFileCount = sourceCount,
            minSdkValues = minSdk.toList(),
            compileSdkValues = compileSdk.toList(),
            targetSdkValues = targetSdk.toList(),
            namespaces = namespaces.toList(),
            applicationIds = applicationIds.toList(),
            dependencies = dependencies.toList().take(80),
            detectedApiReferences = apiReferences.toSortedMap(),
            warnings = warnings.distinct()
        )
    }

    private fun capture(content: String, pattern: Regex, output: MutableSet<String>) {
        pattern.findAll(content).forEach { match ->
            match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }?.let(output::add)
        }
    }
}
