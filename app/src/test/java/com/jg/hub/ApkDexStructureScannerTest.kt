package com.jg.hub

import com.jg.hub.core.ApkDexStructureScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkDexStructureScannerTest {
    @Test
    fun malformedDexReturnsWarningInsteadOfCrashing() {
        val apk = File.createTempFile("jg_dex_structure_bad_", ".apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(byteArrayOf(1, 2, 3, 4))
            zip.closeEntry()
        }
        try {
            val report = ApkDexStructureScanner.scan(apk)
            assertTrue(report.candidates.isEmpty())
            assertTrue(report.warnings.isNotEmpty())
        } finally {
            apk.delete()
        }
    }

    @Test
    fun apkWithoutDexProducesEmptyStructuralReport() {
        val apk = File.createTempFile("jg_dex_structure_empty_", ".apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("assets/readme.txt"))
            zip.write("nothing to inspect".toByteArray())
            zip.closeEntry()
        }
        try {
            val report = ApkDexStructureScanner.scan(apk)
            assertTrue(report.dexFilesScanned == 0)
            assertTrue(report.candidates.isEmpty())
        } finally {
            apk.delete()
        }
    }
}
