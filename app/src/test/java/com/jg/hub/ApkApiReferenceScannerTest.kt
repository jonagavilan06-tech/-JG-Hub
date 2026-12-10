package com.jg.hub

import com.jg.hub.core.ApkApiReferenceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ApkApiReferenceScannerTest {
    @Test
    fun detectsKnownFrameworkApiReferenceFromDexMethodTable() {
        val apk = createApkWithDex("Landroid/app/NotificationChannel;", "<init>")
        try {
            val result = ApkApiReferenceScanner.scan(apk)
            assertEquals(1, result.scannedDexFiles)
            assertEquals(1, result.androidFrameworkMethodReferences)
            assertTrue(result.knownRequirements.any {
                it.owner == "Landroid/app/NotificationChannel;" &&
                    it.methodName == "<init>" && it.introducedApi == 26
            })
        } finally {
            apk.delete()
        }
    }

    @Test
    fun ignoresNonFrameworkMethodReferences() {
        val apk = createApkWithDex("Lcom/example/MyClass;", "doWork")
        try {
            val result = ApkApiReferenceScanner.scan(apk)
            assertEquals(0, result.androidFrameworkMethodReferences)
            assertTrue(result.knownRequirements.isEmpty())
        } finally {
            apk.delete()
        }
    }

    @Test
    fun reportsMalformedDexWithoutCrashingWholeAnalysis() {
        val apk = File.createTempFile("jg_bad_dex_", ".apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(byteArrayOf(1, 2, 3, 4))
            zip.closeEntry()
        }
        try {
            val result = ApkApiReferenceScanner.scan(apk)
            assertEquals(0, result.scannedDexFiles)
            assertTrue(result.warnings.isNotEmpty())
        } finally {
            apk.delete()
        }
    }

    private fun createApkWithDex(owner: String, method: String): File {
        val headerSize = 112
        val stringIdsOffset = headerSize
        val typeIdsOffset = stringIdsOffset + 8
        val methodIdsOffset = typeIdsOffset + 4
        val stringDataOffset = methodIdsOffset + 8
        val ownerBytes = owner.toByteArray(Charsets.UTF_8)
        val methodBytes = method.toByteArray(Charsets.UTF_8)
        val ownerData = byteArrayOf(ownerBytes.size.toByte()) + ownerBytes + byteArrayOf(0)
        val methodDataOffset = stringDataOffset + ownerData.size
        val methodData = byteArrayOf(methodBytes.size.toByte()) + methodBytes + byteArrayOf(0)
        val fileSize = methodDataOffset + methodData.size
        val dex = ByteBuffer.allocate(fileSize).order(ByteOrder.LITTLE_ENDIAN)
        dex.put(byteArrayOf('d'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), '\n'.code.toByte(), '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0))
        dex.position(32); dex.putInt(fileSize)
        dex.position(36); dex.putInt(112)
        dex.position(40); dex.putInt(0x12345678)
        dex.position(56); dex.putInt(2); dex.putInt(stringIdsOffset)
        dex.position(64); dex.putInt(1); dex.putInt(typeIdsOffset)
        dex.position(88); dex.putInt(1); dex.putInt(methodIdsOffset)
        dex.position(stringIdsOffset); dex.putInt(stringDataOffset); dex.putInt(methodDataOffset)
        dex.position(typeIdsOffset); dex.putInt(0)
        dex.position(methodIdsOffset); dex.putShort(0); dex.putShort(0); dex.putInt(1)
        dex.position(stringDataOffset); dex.put(ownerData)
        dex.position(methodDataOffset); dex.put(methodData)

        val file = File.createTempFile("jg_dex_test_", ".apk")
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(dex.array())
            zip.closeEntry()
        }
        return file
    }
}
