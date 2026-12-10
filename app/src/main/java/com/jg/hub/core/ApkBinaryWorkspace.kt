package com.jg.hub.core

import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

data class ApkWorkspaceReport(
    val workspacePath: String,
    val originalSha256: String,
    val entryCount: Int,
    val dexFiles: List<String>,
    val nativeLibraries: List<String>,
    val hasManifest: Boolean,
    val hasResources: Boolean,
    val warnings: List<String>
)

object ApkBinaryWorkspace {
    private const val MAX_APK_BYTES = 200L * 1024L * 1024L
    private const val MAX_ENTRY_BYTES = 64L * 1024L * 1024L
    private const val MAX_EXPANDED_BYTES = 500L * 1024L * 1024L
    private const val MAX_ENTRIES = 10_000

    fun prepare(source: File, appFilesDir: File): ApkWorkspaceReport {
        require(source.isFile) { "No se encontró el APK seleccionado." }
        require(source.length() in 1..MAX_APK_BYTES) { "El APK debe pesar entre 1 byte y 200 MB." }

        val root = File(appFilesDir, "apk-workspaces")
        check(root.exists() || root.mkdirs()) { "No se pudo crear el espacio privado de trabajo." }
        val workspace = File(root, "workspace_${System.currentTimeMillis()}_${System.nanoTime()}")
        val original = File(workspace, "original.apk")
        val extracted = File(workspace, "extracted")
        check(extracted.mkdirs()) { "No se pudo crear la carpeta de extracción." }

        val warnings = mutableListOf<String>()
        val dex = mutableListOf<String>()
        val libraries = mutableListOf<String>()
        var count = 0
        var expanded = 0L
        var manifest = false
        var resources = false

        try {
            source.inputStream().use { input ->
                FileOutputStream(original).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        copied += read
                        require(copied <= MAX_APK_BYTES) { "El APK supera el límite de 200 MB." }
                        output.write(buffer, 0, read)
                    }
                }
            }

            ZipFile(original).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    count++
                    require(count <= MAX_ENTRIES) { "El APK supera el límite de $MAX_ENTRIES entradas." }
                    if (entry.isDirectory) continue

                    val relative = entry.name.replace('\\', '/')
                    val segments = relative.split('/')
                    require(relative.isNotBlank() && !relative.startsWith("/") &&
                        !relative.contains(':') && segments.none { it == ".." || it.isBlank() }) {
                        "Ruta insegura detectada dentro del APK: ${entry.name}"
                    }
                    if (entry.size > MAX_ENTRY_BYTES) {
                        warnings += "Se omitió $relative: supera 64 MB."
                        continue
                    }

                    val target = File(extracted, relative).canonicalFile
                    val base = extracted.canonicalFile
                    require(target.path.startsWith(base.path + File.separator)) {
                        "La entrada intenta salir de la carpeta de extracción."
                    }
                    target.parentFile?.let { parent ->
                        check(parent.exists() || parent.mkdirs()) { "No se pudo crear una carpeta interna." }
                    }

                    var written = 0L
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                written += read
                                expanded += read
                                require(written <= MAX_ENTRY_BYTES && expanded <= MAX_EXPANDED_BYTES) {
                                    "Se superó el límite de extracción segura."
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }

                    when {
                        relative == "AndroidManifest.xml" -> manifest = true
                        relative == "resources.arsc" -> resources = true
                        relative.matches(Regex("classes(?:[2-9][0-9]*|1[0-9]+)?\\.dex")) -> dex += relative
                        relative.startsWith("lib/") && relative.endsWith(".so") -> libraries += relative
                    }
                }
            }

            require(manifest) { "El archivo ZIP no contiene AndroidManifest.xml; no parece un APK válido." }
            val digest = MessageDigest.getInstance("SHA-256")
            original.inputStream().use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) digest.update(buffer, 0, read)
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            return ApkWorkspaceReport(
                workspacePath = workspace.absolutePath,
                originalSha256 = hash,
                entryCount = count,
                dexFiles = dex.sorted(),
                nativeLibraries = libraries.sorted(),
                hasManifest = manifest,
                hasResources = resources,
                warnings = warnings
            )
        } catch (error: Exception) {
            workspace.deleteRecursively()
            throw error
        }
    }
}
