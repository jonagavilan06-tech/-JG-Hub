package com.jg.hub.core

import java.io.InputStream
import java.io.OutputStream

object ApkFileSafety {
    const val MAX_APK_SIZE_BYTES = 200L * 1024L * 1024L

    fun copyLimited(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long = MAX_APK_SIZE_BYTES
    ): Long {
        require(maxBytes > 0L) { "El límite debe ser mayor que cero." }
        val buffer = ByteArray(16 * 1024)
        var totalBytes = 0L

        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            totalBytes += count
            require(totalBytes <= maxBytes) {
                "El APK supera el límite de análisis de ${maxBytes / (1024 * 1024)} MB."
            }
            output.write(buffer, 0, count)
        }
        return totalBytes
    }
}
