package com.jg.hub.core

import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

data class ApkUniversalCheck(
    val title: String,
    val status: String,
    val detail: String,
    val blocking: Boolean = false
)

data class ApkUniversalAssessment(
    val apkSha256: String,
    val entryCount: Int,
    val dexCount: Int,
    val nativeAbis: List<String>,
    val checks: List<ApkUniversalCheck>,
    val blockers: List<String>,
    val warnings: List<String>,
    val requiresNewSignature: Boolean,
    val inspectionComplete: Boolean,
    val safeAutomaticPatchAvailable: Boolean
)

/**
 * Generic preflight for arbitrary APK packages.
 *
 * This class deliberately does not guess which business rules to remove or rewrite.
 * It identifies packaging constraints and produces a modification-readiness report.
 * Any bytecode/resource change invalidates the APK signature and requires re-signing.
 */
object ApkUniversalModificationPlanner {
    private const val MAX_ENTRIES = 10_000
    private const val MAX_TOTAL_DECLARED_BYTES = 700L * 1024L * 1024L

    fun assess(
        apkFile: File,
        workspace: ApkWorkspaceReport,
        dexReport: ApkDexStructureReport?,
        targetApi: Int,
        deviceAbis: List<String>
    ): ApkUniversalAssessment {
        require(apkFile.isFile) { "No existe el APK original del espacio de trabajo." }
        require(targetApi > 0) { "La API Android objetivo no es válida." }

        val checks = mutableListOf<ApkUniversalCheck>()
        val blockers = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val nativeAbis = workspace.nativeLibraries.mapNotNull { path ->
            path.removePrefix("lib/").substringBefore('/').takeIf { it.isNotBlank() }
        }.distinct().sorted()
        var entryCount = 0
        var declaredBytes = 0L
        var hasManifest = false
        var hasResources = false
        var hasSplitMetadata = false
        var hasDynamicCode = false
        var unsafePath = false
        var duplicateEntry = false
        val names = HashSet<String>()

        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                entryCount++
                if (entryCount > MAX_ENTRIES) {
                    blockers += "El APK supera el límite de $MAX_ENTRIES entradas admitidas por este análisis."
                    break
                }
                if (!names.add(entry.name)) duplicateEntry = true
                val segments = entry.name.replace('\\\\', '/').split('/')
                if (entry.name.startsWith("/") || entry.name.contains(':') ||
                    segments.any { it == ".." || it.isBlank() }) {
                    unsafePath = true
                }
                if (entry.size > 0L) declaredBytes += entry.size
                if (declaredBytes > MAX_TOTAL_DECLARED_BYTES) {
                    blockers += "El tamaño expandido declarado supera el límite de seguridad de 700 MB."
                    break
                }
                val name = entry.name
                if (name == "AndroidManifest.xml") hasManifest = true
                if (name == "resources.arsc") hasResources = true
                if (name == "toc.pb" || name.startsWith("splits/") || name.startsWith("base/")) {
                    hasSplitMetadata = true
                }
                val lower = name.lowercase(Locale.ROOT)
                if (lower.startsWith("assets/") &&
                    (lower.endsWith(".dex") || lower.endsWith(".jar") ||
                        lower.endsWith(".apk") || lower.endsWith(".so"))) {
                    hasDynamicCode = true
                }
            }
        }

        checks += ApkUniversalCheck(
            "Estructura del paquete",
            if (hasManifest) "Correcto" else "Bloqueado",
            if (hasManifest) "Se encontró AndroidManifest.xml." else "No se encontró AndroidManifest.xml; no es un APK convencional válido.",
            blocking = !hasManifest
        )
        if (!hasManifest) blockers += "Falta AndroidManifest.xml."
        checks += ApkUniversalCheck(
            "Recursos",
            if (hasResources) "Detectados" else "No detectados",
            if (hasResources) "Se encontró resources.arsc; los recursos deben conservarse durante la reconstrucción."
            else "No se encontró resources.arsc. Puede ser un paquete especial o incompleto; requiere inspección."
        )
        if (!hasResources) warnings += "No se detectó resources.arsc; no se debe asumir que el APK puede reconstruirse como uno convencional."
        checks += ApkUniversalCheck(
            "DEX / bytecode",
            if (workspace.dexFiles.isNotEmpty()) "Detectado" else "Ausente",
            "DEX en el paquete: ${workspace.dexFiles.size}. Métodos examinados: ${dexReport?.methodCount ?: 0}.",
            blocking = workspace.dexFiles.isEmpty()
        )
        if (workspace.dexFiles.isEmpty()) blockers += "No hay DEX convencional para el motor actual; puede tratarse de una app nativa o empaquetada de otra forma."
        if (dexReport == null) warnings += "El análisis estructural DEX todavía no se ejecutó."
        dexReport?.warnings?.let { warnings += it }

        checks += ApkUniversalCheck(
            "Bibliotecas nativas",
            if (nativeAbis.isEmpty()) "No detectadas" else "Detectadas",
            if (nativeAbis.isEmpty()) "No se encontraron bibliotecas .so dentro de lib/."
            else "ABI incluidas: ${nativeAbis.joinToString()}. ABI del dispositivo: ${deviceAbis.joinToString()}."
        )
        if (nativeAbis.isNotEmpty() && deviceAbis.isNotEmpty() && nativeAbis.none { it in deviceAbis }) {
            blockers += "Ninguna ABI nativa incluida coincide con el dispositivo objetivo."
        }
        if (nativeAbis.isEmpty()) warnings += "No se detectaron bibliotecas nativas; no significa que no exista código nativo cargado dinámicamente."
        checks += ApkUniversalCheck(
            "Paquete dividido",
            if (hasSplitMetadata) "Detectado" else "No detectado",
            if (hasSplitMetadata) "Se detectaron indicios de APK dividido/App Bundle. Se necesita el conjunto completo de splits para reconstruirlo correctamente."
            else "No se detectaron indicadores habituales de paquete dividido.",
            blocking = hasSplitMetadata
        )
        if (hasSplitMetadata) blockers += "El archivo parece pertenecer a un conjunto de APK divididos; un APK aislado puede no contener todos los recursos o módulos."
        checks += ApkUniversalCheck(
            "Código cargado dinámicamente",
            if (hasDynamicCode) "Detectado" else "No detectado",
            if (hasDynamicCode) "Hay DEX/JAR/APK/SO bajo assets/. El análisis del DEX principal no cubre necesariamente ese código."
            else "No se detectó código dinámico con las extensiones conocidas."
        )
        if (hasDynamicCode) warnings += "El código cargado dinámicamente puede contener lógica y APIs que el análisis DEX principal no ve."
        checks += ApkUniversalCheck(
            "Integridad del archivo",
            if (unsafePath || duplicateEntry) "Revisión requerida" else "Sin anomalías ZIP conocidas",
            "Entradas: $entryCount. Rutas inseguras: $unsafePath. Entradas duplicadas: $duplicateEntry.",
            blocking = unsafePath || duplicateEntry
        )
        if (unsafePath) blockers += "El ZIP contiene rutas inseguras; se bloquea cualquier reconstrucción."
        if (duplicateEntry) blockers += "El ZIP contiene nombres de entrada duplicados; se bloquea cualquier reconstrucción."
        checks += ApkUniversalCheck(
            "Firma APK",
            "Requiere nueva firma",
            "Cualquier modificación del manifiesto, recursos o DEX invalida la firma original. La APK modificada debe firmarse con una clave propia."
        )
        checks += ApkUniversalCheck(
            "Compatibilidad Android",
            "No demostrada",
            "Objetivo API $targetApi. El minSdk, las referencias de API, dependencias, código dinámico y comportamiento en ejecución deben validarse por separado."
        )
        warnings += "Este análisis estático no puede garantizar compatibilidad ni ausencia de errores en todas las funciones."
        warnings += "Las validaciones remotas, datos del servidor, ofuscación y lógica desconocida no se pueden inferir con certeza solo por nombres o cadenas."
        warnings += "No se aplican cambios automáticos a pagos, licencias, suscripciones ni controles de acceso de terceros."

        val inspectionComplete = blockers.isEmpty() && dexReport != null
        return ApkUniversalAssessment(
            apkSha256 = workspace.originalSha256,
            entryCount = entryCount,
            dexCount = workspace.dexFiles.size,
            nativeAbis = nativeAbis,
            checks = checks,
            blockers = blockers.distinct(),
            warnings = warnings.distinct(),
            requiresNewSignature = true,
            inspectionComplete = inspectionComplete,
            safeAutomaticPatchAvailable = false
        )
    }
}
