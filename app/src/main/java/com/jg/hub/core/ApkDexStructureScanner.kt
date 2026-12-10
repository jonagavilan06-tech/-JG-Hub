package com.jg.hub.core

import org.jf.dexlib2.Opcodes
import org.jf.dexlib2.dexbacked.DexBackedDexFile
import org.jf.dexlib2.iface.instruction.OffsetInstruction
import org.jf.dexlib2.iface.instruction.ReferenceInstruction
import org.jf.dexlib2.iface.reference.MethodReference
import org.jf.dexlib2.iface.reference.StringReference
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.LinkedHashMap
import java.util.Locale
import java.util.zip.ZipFile

data class ApkDexMethodCandidate(
    val dexFile: String,
    val classDescriptor: String,
    val methodName: String,
    val signature: String,
    val accessFlags: Int,
    val registerCount: Int,
    val instructionCount: Int,
    val stringClues: List<String>,
    val invokedMethods: List<String>,
    val instructionPreview: List<String>,
    val matchReasons: List<String>
)

data class ApkDexStructureReport(
    val dexFilesScanned: Int,
    val classCount: Int,
    val methodCount: Int,
    val methodsWithCode: Int,
    val instructionCount: Long,
    val invokeInstructionCount: Long,
    val candidates: List<ApkDexMethodCandidate>,
    val warnings: List<String>,
    val candidatesTruncated: Boolean
)

/**
 * Read-only structural inspection of DEX code. It never rewrites the input APK or DEX.
 * Keyword matches are investigative clues, not proof of a premium check or entitlement gate.
 */
object ApkDexStructureScanner {
    private const val MAX_DEX_FILES = 16
    private const val MAX_DEX_BYTES = 64L * 1024L * 1024L
    private const val MAX_TOTAL_DEX_BYTES = 128L * 1024L * 1024L
    private const val MAX_INSTRUCTIONS = 2_000_000L
    private const val MAX_CANDIDATES = 250
    private const val MAX_CLUES_PER_METHOD = 8
    private const val MAX_CALLS_PER_METHOD = 16
    private const val MAX_PREVIEW_INSTRUCTIONS = 120
    private const val MAX_TEXT_LENGTH = 180

    private val keywords = listOf(
        "premium", "ispro", "is_pro", "subscription", "subscribe", "billing",
        "purchase", "entitlement", "license", "licence", "trial", "paywall",
        "unlock", "upgrade", "profeature", "hasaccess", "is_premium"
    )

    fun scan(apkFile: File): ApkDexStructureReport {
        require(apkFile.isFile) { "El APK seleccionado no existe." }
        val candidates = LinkedHashMap<String, ApkDexMethodCandidate>()
        val warnings = mutableListOf<String>()
        var dexFilesScanned = 0
        var classCount = 0
        var methodCount = 0
        var methodsWithCode = 0
        var instructionCount = 0L
        var invokeInstructionCount = 0L
        var totalDexBytes = 0L
        var candidatesTruncated = false
        var instructionLimitReached = false

        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (!isDexName(entry.name)) continue
                if (dexFilesScanned >= MAX_DEX_FILES) {
                    warnings += "Se alcanzó el límite de $MAX_DEX_FILES archivos DEX."
                    break
                }
                if (entry.size < 0L || entry.size > MAX_DEX_BYTES) {
                    warnings += "Se omitió ${entry.name}: tamaño desconocido o superior a 64 MB."
                    continue
                }
                if (totalDexBytes + entry.size > MAX_TOTAL_DEX_BYTES) {
                    warnings += "Se alcanzó el límite acumulado de 128 MB de DEX."
                    break
                }

                val dexBytes = try {
                    zip.getInputStream(entry).use { input ->
                        val output = ByteArrayOutputStream(minOf(entry.size, 1024L * 1024L).toInt())
                        val buffer = ByteArray(32 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            total += read
                            require(total <= MAX_DEX_BYTES) { "El DEX supera el límite real de 64 MB." }
                            output.write(buffer, 0, read)
                        }
                        output.toByteArray()
                    }
                } catch (error: Exception) {
                    warnings += "No se pudo leer ${entry.name}: ${error.message ?: "error desconocido"}."
                    continue
                }

                if (totalDexBytes + dexBytes.size > MAX_TOTAL_DEX_BYTES) {
                    warnings += "Se alcanzó el límite acumulado de 128 MB de DEX."
                    break
                }
                totalDexBytes += dexBytes.size

                try {
                    val dex = DexBackedDexFile.fromInputStream(Opcodes.getDefault(), dexBytes.inputStream())
                    dexFilesScanned++
                    for (classDef in dex.classes) {
                        classCount++
                        for (method in classDef.methods) {
                            methodCount++
                            val implementation = method.implementation ?: continue
                            methodsWithCode++
                            var methodInstructions = 0
                            val stringClues = LinkedHashMap<String, String>()
                            val invokedMethods = LinkedHashMap<String, String>()
                            val instructionPreview = ArrayList<String>(MAX_PREVIEW_INSTRUCTIONS)
                            val reasons = LinkedHashMap<String, String>()
                            var codeAddress = 0

                            for (instruction in implementation.instructions) {
                                instructionCount++
                                methodInstructions++
                                if (instructionCount > MAX_INSTRUCTIONS) {
                                    instructionLimitReached = true
                                    break
                                }
                                val reference = (instruction as? ReferenceInstruction)?.reference
                                if (instructionPreview.size < MAX_PREVIEW_INSTRUCTIONS) {
                                    val referenceText = when (reference) {
                                        is StringReference -> " string=[" + reference.string
                                            .replace("\n", " ")
                                            .replace("\r", " ")
                                            .take(MAX_TEXT_LENGTH) + "]"
                                        is MethodReference -> {
                                            val params = reference.parameterTypes.joinToString(
                                                prefix = "(", postfix = ")"
                                            ) { it.toString() }
                                            " method=${reference.definingClass}->${reference.name}$params${reference.returnType}"
                                        }
                                        else -> ""
                                    }
                                    val branchText = (instruction as? OffsetInstruction)
                                        ?.let { " target=${codeAddress + it.codeOffset}" }.orEmpty()
                                    instructionPreview += "%04x: %s%s%s".format(
                                        codeAddress,
                                        instruction.opcode.name,
                                        referenceText,
                                        branchText
                                    )
                                }
                                when (reference) {
                                    is StringReference -> {
                                        val value = reference.string
                                        val normalized = value.lowercase(Locale.ROOT)
                                        val matched = keywords.filter { normalized.contains(it) }
                                        if (matched.isNotEmpty()) {
                                            if (stringClues.size < MAX_CLUES_PER_METHOD) {
                                                stringClues.putIfAbsent(value.take(MAX_TEXT_LENGTH), value.take(MAX_TEXT_LENGTH))
                                            }
                                            matched.forEach { keyword ->
                                                reasons.putIfAbsent("cadena:$keyword", "Cadena DEX relacionada con '$keyword'.")
                                            }
                                        }
                                    }
                                    is MethodReference -> {
                                        val owner = reference.definingClass
                                        val name = reference.name
                                        val signature = reference.parameterTypes.joinToString(
                                            prefix = "(", postfix = ")"
                                        ) { it.toString() } + reference.returnType
                                        val target = "$owner->$name$signature"
                                        val normalized = (owner + name).lowercase(Locale.ROOT)
                                        val matched = keywords.filter { normalized.contains(it) }
                                        if (instruction.opcode.name.startsWith("invoke")) {
                                            invokeInstructionCount++
                                            if (invokedMethods.size < MAX_CALLS_PER_METHOD) {
                                                invokedMethods.putIfAbsent(target.take(MAX_TEXT_LENGTH), target.take(MAX_TEXT_LENGTH))
                                            }
                                        }
                                        matched.forEach { keyword ->
                                            reasons.putIfAbsent("llamada:$keyword", "Llamada DEX relacionada con '$keyword'.")
                                        }
                                    }
                                }
                                codeAddress += instruction.codeUnits
                            }

                            if (reasons.isNotEmpty()) {
                                val signature = method.parameterTypes.joinToString(
                                    prefix = "(", postfix = ")"
                                ) { it.toString() } + method.returnType
                                val key = "${classDef.type}->${method.name}$signature"
                                if (candidates.size < MAX_CANDIDATES) {
                                    candidates.putIfAbsent(
                                        key,
                                        ApkDexMethodCandidate(
                                            dexFile = entry.name,
                                            classDescriptor = classDef.type,
                                            methodName = method.name,
                                            signature = signature,
                                            accessFlags = method.accessFlags,
                                            registerCount = implementation.registerCount,
                                            instructionCount = methodInstructions,
                                            stringClues = stringClues.values.toList(),
                                            invokedMethods = invokedMethods.values.toList(),
                                            instructionPreview = instructionPreview.toList(),
                                            matchReasons = reasons.values.toList()
                                        )
                                    )
                                } else {
                                    candidatesTruncated = true
                                }
                            }
                            if (instructionLimitReached) break
                        }
                        if (instructionLimitReached) break
                    }
                } catch (error: Exception) {
                    warnings += "No se pudo interpretar ${entry.name}: ${error.message ?: "DEX no válido"}."
                }
                if (instructionLimitReached) {
                    warnings += "Se alcanzó el límite de seguridad de $MAX_INSTRUCTIONS instrucciones."
                    break
                }
            }
        }

        if (candidatesTruncated) {
            warnings += "Se muestran como máximo $MAX_CANDIDATES métodos candidatos."
        }
        return ApkDexStructureReport(
            dexFilesScanned = dexFilesScanned,
            classCount = classCount,
            methodCount = methodCount,
            methodsWithCode = methodsWithCode,
            instructionCount = instructionCount,
            invokeInstructionCount = invokeInstructionCount,
            candidates = candidates.values.toList(),
            warnings = warnings.distinct(),
            candidatesTruncated = candidatesTruncated
        )
    }

    private fun isDexName(name: String): Boolean =
        name == "classes.dex" || name.matches(Regex("classes(?:[2-9][0-9]*|1[0-9]+)\\.dex"))
}
