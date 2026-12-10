package com.jg.hub.core

import org.jf.dexlib2.Opcodes
import org.jf.dexlib2.dexbacked.DexBackedDexFile
import org.jf.dexlib2.iface.instruction.ReferenceInstruction
import org.jf.dexlib2.iface.reference.MethodReference
import java.io.File
import java.util.LinkedHashMap
import java.util.zip.ZipFile

data class ApkDexCallSite(
    val callerClass: String,
    val callerMethod: String,
    val callerSignature: String,
    val targetOwner: String,
    val targetMethod: String,
    val introducedApi: Int,
    val androidRelease: String
)

data class ApkDexCallSiteAnalysis(
    val callSites: List<ApkDexCallSite>,
    val warnings: List<String>
)

object ApkDexCallSiteScanner {
    private const val MAX_DEX_FILES = 16
    private const val MAX_DEX_BYTES = 64L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 128L * 1024L * 1024L
    private const val MAX_CALL_SITES = 500

    fun scan(apkFile: File, knownRequirements: List<ApkKnownApiRequirement>): ApkDexCallSiteAnalysis {
        require(apkFile.isFile) { "El APK seleccionado no existe." }
        if (knownRequirements.isEmpty()) return ApkDexCallSiteAnalysis(emptyList(), emptyList())
        val known = knownRequirements.associateBy { it.owner to it.methodName }
        val found = LinkedHashMap<String, ApkDexCallSite>()
        val warnings = mutableListOf<String>()
        var dexCount = 0
        var totalBytes = 0L

        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements() && dexCount < MAX_DEX_FILES && found.size < MAX_CALL_SITES) {
                val entry = entries.nextElement()
                if (entry.name != "classes.dex" &&
                    !entry.name.matches(Regex("classes(?:[2-9][0-9]*|1[0-9]+)\\.dex"))
                ) continue
                if (entry.size < 0L || entry.size > MAX_DEX_BYTES) {
                    warnings += "Se omitió ${entry.name}: tamaño no válido o superior a 64 MB."
                    continue
                }
                if (totalBytes + entry.size > MAX_TOTAL_BYTES) {
                    warnings += "Se alcanzó el límite total de 128 MB de DEX."
                    break
                }
                try {
                    zip.getInputStream(entry).use { input ->
                        val dex = DexBackedDexFile.fromInputStream(Opcodes.getDefault(), input)
                        dex.classes.forEach { classDef ->
                            classDef.methods.forEach { method ->
                                val implementation = method.implementation ?: return@forEach
                                val signature = method.parameterTypes.joinToString(
                                    prefix = "(", postfix = ")"
                                ) { it.toString() } + method.returnType
                                implementation.instructions.forEach instructionLoop@{ instruction ->
                                    if (found.size >= MAX_CALL_SITES) return@instructionLoop
                                    val reference = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                                        ?: return@instructionLoop
                                    val requirement = known[reference.definingClass to reference.name]
                                        ?: return@instructionLoop
                                    val caller = classDef.type
                                    val key = "$caller#${method.name}$signature#${reference.definingClass}#${reference.name}"
                                    found.putIfAbsent(
                                        key,
                                        ApkDexCallSite(
                                            callerClass = caller,
                                            callerMethod = method.name,
                                            callerSignature = signature,
                                            targetOwner = reference.definingClass,
                                            targetMethod = reference.name,
                                            introducedApi = requirement.introducedApi,
                                            androidRelease = requirement.androidRelease
                                        )
                                    )
                                }
                            }
                        }
                    }
                    dexCount++
                    totalBytes += entry.size
                } catch (error: Exception) {
                    warnings += "No se pudieron localizar métodos en ${entry.name}: ${error.message ?: "DEX no válido"}."
                }
            }
            if (dexCount >= MAX_DEX_FILES && entries.hasMoreElements()) {
                warnings += "Se alcanzó el límite de $MAX_DEX_FILES archivos DEX."
            }
        }
        if (found.size >= MAX_CALL_SITES) {
            warnings += "Se limitaron los resultados a $MAX_CALL_SITES llamadas."
        }
        return ApkDexCallSiteAnalysis(found.values.toList(), warnings.distinct())
    }
}
