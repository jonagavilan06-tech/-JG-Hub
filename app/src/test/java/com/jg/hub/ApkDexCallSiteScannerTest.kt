package com.jg.hub

import com.jg.hub.core.ApkDexCallSiteScanner
import com.jg.hub.core.ApkKnownApiRequirement
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkDexCallSiteScannerTest {
    @Test
    fun malformedDexProducesWarningWithoutCrashing() {
        val apk = File.createTempFile("jg_callsite_bad_", ".apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(byteArrayOf(1, 2, 3, 4))
            zip.closeEntry()
        }
        try {
            val result = ApkDexCallSiteScanner.scan(
                apk,
                listOf(
                    ApkKnownApiRequirement(
                        owner = "Landroid/app/NotificationChannel;",
                        methodName = "<init>",
                        introducedApi = 26,
                        androidRelease = "Android 8.0",
                        reason = "Prueba"
                    )
                )
            )
            assertTrue(result.callSites.isEmpty())
            assertTrue(result.warnings.isNotEmpty())
        } finally {
            apk.delete()
        }
    }

    @Test
    fun emptyKnownApiListSkipsDexTraversal() {
        val apk = File.createTempFile("jg_callsite_empty_", ".apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(byteArrayOf(1, 2, 3, 4))
            zip.closeEntry()
        }
        try {
            val result = ApkDexCallSiteScanner.scan(apk, emptyList())
            assertTrue(result.callSites.isEmpty())
            assertTrue(result.warnings.isEmpty())
        } finally {
            apk.delete()
        }
    }
}
