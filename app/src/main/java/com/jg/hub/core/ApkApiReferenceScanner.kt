package com.jg.hub.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.LinkedHashMap
import java.util.zip.ZipFile

data class ApkKnownApiRequirement(
    val owner: String,
    val methodName: String,
    val introducedApi: Int,
    val androidRelease: String,
    val reason: String
)

data class ApkApiAnalysis(
    val scannedDexFiles: Int,
    val androidFrameworkMethodReferences: Int,
    val knownRequirements: List<ApkKnownApiRequirement>,
    val warnings: List<String>
)

object ApkApiReferenceScanner {
    private const val MAX_DEX_FILES = 16
    private const val MAX_DEX_BYTES = 64 * 1024 * 1024
    private const val MAX_TOTAL_DEX_BYTES = 128 * 1024 * 1024
    internal const val MAX_TABLE_ITEMS = 1_000_000

    private data class ApiRule(
        val owner: String,
        val method: String,
        val api: Int,
        val release: String,
        val reason: String
    )

    private val rules = listOf(
        ApiRule("Landroid/os/LocaleList;", "<init>", 24, "Android 7.0", "LocaleList se incorporó en Android 7."),
        ApiRule("Landroid/os/LocaleList;", "getDefault", 24, "Android 7.0", "La API LocaleList requiere Android 7 o posterior."),
        ApiRule("Landroid/app/NotificationChannel;", "<init>", 26, "Android 8.0", "Los canales de notificación se incorporaron en Android 8."),
        ApiRule("Landroid/app/NotificationManager;", "createNotificationChannel", 26, "Android 8.0", "La creación de canales de notificación requiere Android 8."),
        ApiRule("Landroid/app/NotificationManager;", "createNotificationChannels", 26, "Android 8.0", "La creación masiva de canales requiere Android 8."),
        ApiRule("Landroid/app/Notification\$Builder;", "setChannelId", 26, "Android 8.0", "La asignación de canal de notificación requiere Android 8."),
        ApiRule("Landroid/app/PictureInPictureParams\$Builder;", "<init>", 26, "Android 8.0", "Picture-in-Picture params se incorporó en Android 8."),
        ApiRule("Landroid/app/Activity;", "enterPictureInPictureMode", 24, "Android 7.0", "El modo Picture-in-Picture de Activity se incorporó en Android 7."),
        ApiRule("Landroid/hardware/biometrics/BiometricPrompt\$Builder;", "<init>", 28, "Android 9", "La API BiometricPrompt del framework se incorporó en Android 9."),
        ApiRule("Landroid/app/role/RoleManager;", "isRoleAvailable", 29, "Android 10", "RoleManager se incorporó en Android 10."),
        ApiRule("Landroid/content/pm/PackageInfo;", "getLongVersionCode", 28, "Android 9", "getLongVersionCode se incorporó en Android 9."),
        ApiRule("Ljava/time/LocalDate;", "now", 26, "Android 8.0", "java.time está disponible nativamente desde Android 8."),
        ApiRule("Ljava/time/LocalDateTime;", "now", 26, "Android 8.0", "java.time está disponible nativamente desde Android 8."),
        ApiRule("Ljava/nio/file/Files;", "readAllBytes", 26, "Android 8.0", "La API Files.readAllBytes requiere Android 8."),
        ApiRule("Ljava/nio/file/Files;", "write", 26, "Android 8.0", "La API Files.write requiere Android 8."),
        ApiRule("Ljava/util/stream/Stream;", "forEach", 24, "Android 7.0", "Java Stream está disponible en Android desde API 24.")
    )
    private val rulesByMethod = rules.associate { rule ->
        (rule.owner to rule.method) to ApkKnownApiRequirement(
            rule.owner, rule.method, rule.api, rule.release, rule.reason
        )
    }

    fun scan(apkFile: File): ApkApiAnalysis {
        require(apkFile.isFile) { "El APK seleccionado no existe." }
        val findings = LinkedHashMap<String, ApkKnownApiRequirement>()
        val warnings = mutableListOf<String>()
        var scanned = 0
        var totalBytes = 0L
        var frameworkReferences = 0

        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.name != "classes.dex" &&
                    !entry.name.matches(Regex("classes(?:[2-9][0-9]*|1[0-9]+)\\.dex"))
                ) continue
                if (scanned >= MAX_DEX_FILES) {
                    warnings += "Se alcanzó el límite de $MAX_DEX_FILES archivos DEX."
                    break
                }
                if (entry.size < 0L || entry.size > MAX_DEX_BYTES) {
                    warnings += "Se omitió " + entry.name + ": tamaño no verificable o superior a 64 MB."
                    continue
                }
                if (totalBytes + entry.size > MAX_TOTAL_DEX_BYTES) {
                    warnings += "Se alcanzó el límite total de 128 MB de DEX."
                    break
                }
                val bytes = zip.getInputStream(entry).use { input ->
                    val initialCapacity = if (entry.size > 0L) minOf(entry.size, 1024L * 1024L).toInt() else 32 * 1024
                    val output = ByteArrayOutputStream(initialCapacity)
                    val buffer = ByteArray(32 * 1024)
                    var count: Int
                    while (input.read(buffer).also { count = it } >= 0) {
                        if (count == 0) continue
                        require(output.size().toLong() + count <= MAX_DEX_BYTES) {
                            "El archivo DEX supera el límite de 64 MB."
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                totalBytes += bytes.size
                try {
                    val result = DexMethodReferenceReader.read(bytes, rulesByMethod)
                    scanned++
                    frameworkReferences += result.first
                    result.second.forEach { finding ->
                        val key = finding.owner + "#" + finding.methodName + "#" + finding.introducedApi
                        findings.putIfAbsent(key, finding)
                    }
                } catch (error: Exception) {
                    val detail = error.message ?: "DEX no válido"
                    warnings += "No se pudo interpretar " + entry.name + ": " + detail + "."
                }
            }
        }
        return ApkApiAnalysis(
            scannedDexFiles = scanned,
            androidFrameworkMethodReferences = frameworkReferences,
            knownRequirements = findings.values.sortedBy { it.introducedApi },
            warnings = warnings.distinct()
        )
    }
}

private object DexMethodReferenceReader {
    private const val HEADER_SIZE = 112

    fun read(
        bytes: ByteArray,
        rules: Map<Pair<String, String>, ApkKnownApiRequirement>
    ): Pair<Int, List<ApkKnownApiRequirement>> {
        require(bytes.size >= HEADER_SIZE) { "Cabecera DEX incompleta." }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(bytes[0] == 'd'.code.toByte() &&
            bytes[1] == 'e'.code.toByte() &&
            bytes[2] == 'x'.code.toByte() &&
            bytes[3] == '\n'.code.toByte()
        ) { "Firma DEX no reconocida." }

        val declaredFileSize = buffer.getInt(32).toLong() and 0xffffffffL
        val headerSize = buffer.getInt(36)
        require(headerSize == HEADER_SIZE && declaredFileSize <= bytes.size && declaredFileSize >= HEADER_SIZE) {
            "Cabecera o tamaño DEX inconsistente."
        }

        val stringCount = uint(buffer, 56)
        val stringOffset = uint(buffer, 60)
        val typeCount = uint(buffer, 64)
        val typeOffset = uint(buffer, 68)
        val methodCount = uint(buffer, 88)
        val methodOffset = uint(buffer, 92)

        require(stringCount in 1..ApkApiReferenceScanner.MAX_TABLE_ITEMS &&
            typeCount in 1..ApkApiReferenceScanner.MAX_TABLE_ITEMS &&
            methodCount <= ApkApiReferenceScanner.MAX_TABLE_ITEMS
        ) { "Tabla DEX fuera de los límites admitidos." }
        checkRange(stringOffset, stringCount, 4, bytes.size)
        checkRange(typeOffset, typeCount, 4, bytes.size)
        checkRange(methodOffset, methodCount, 8, bytes.size)

        val typeStringIndexes = IntArray(typeCount)
        repeat(typeCount) { index ->
            typeStringIndexes[index] = uint(buffer, typeOffset + index * 4)
            require(typeStringIndexes[index] in 0 until stringCount) {
                "Índice de descriptor DEX inválido."
            }
        }

        val stringCache = HashMap<Int, String>()
        val typeCache = HashMap<Int, String>()
        fun stringAt(index: Int): String = stringCache.getOrPut(index) {
            val dataOffset = uint(buffer, stringOffset + index * 4)
            readString(bytes, dataOffset)
        }
        fun ownerAt(typeIndex: Int): String = typeCache.getOrPut(typeIndex) {
            stringAt(typeStringIndexes[typeIndex])
        }

        val findings = LinkedHashMap<Pair<String, String>, ApkKnownApiRequirement>()
        var frameworkReferences = 0
        repeat(methodCount) { index ->
            val offset = methodOffset + index * 8
            val classIndex = buffer.getShort(offset).toInt() and 0xffff
            val nameIndex = uint(buffer, offset + 4)
            if (classIndex !in typeStringIndexes.indices || nameIndex !in 0 until stringCount) {
                return@repeat
            }
            val owner = ownerAt(classIndex)
            if (!owner.startsWith("Landroid/") && !owner.startsWith("Ljava/")) return@repeat
            frameworkReferences++
            val method = stringAt(nameIndex)
            val finding = rules[owner to method]
            if (finding != null) findings.putIfAbsent(owner to method, finding)
        }
        return frameworkReferences to findings.values.toList()
    }

    private fun uint(buffer: ByteBuffer, offset: Int): Int {
        require(offset >= 0 && offset <= buffer.limit() - 4) { "Offset DEX fuera del archivo." }
        val value = buffer.getInt(offset).toLong() and 0xffffffffL
        require(value <= Int.MAX_VALUE) { "Valor DEX demasiado grande." }
        return value.toInt()
    }

    private fun checkRange(offset: Int, count: Int, itemSize: Int, totalSize: Int) {
        require(offset >= HEADER_SIZE || count == 0) { "Offset de tabla DEX inválido." }
        val end = offset.toLong() + count.toLong() * itemSize
        require(end <= totalSize.toLong()) { "Tabla DEX truncada." }
    }

    private fun readString(bytes: ByteArray, offset: Int): String {
        require(offset in HEADER_SIZE until bytes.size) { "Offset de string DEX inválido." }
        var cursor = offset
        var length = 0
        var shift = 0
        while (true) {
            require(cursor < bytes.size && shift <= 28) { "Longitud ULEB128 inválida." }
            val value = bytes[cursor++].toInt() and 0xff
            length = length or ((value and 0x7f) shl shift)
            if (value and 0x80 == 0) break
            shift += 7
        }
        require(length in 0..4096) { "String DEX demasiado largo." }
        val endLimit = minOf(bytes.size, cursor + length * 3 + 1)
        var end = cursor
        while (end < endLimit && bytes[end] != 0.toByte()) end++
        require(end < endLimit) { "String DEX sin terminador." }
        return bytes.copyOfRange(cursor, end).toString(Charsets.UTF_8)
    }
}
