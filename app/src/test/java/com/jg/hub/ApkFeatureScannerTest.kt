package com.jg.hub

import com.jg.hub.core.ApkFeatureScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkFeatureScannerTest {
    @Test
    fun detectsBillingSubscriptionAndPremiumIndicators() {
        val apk = createApk(
            "classes.dex" to "Lcom/example/BillingClient; subscription premiumAccess".toByteArray(),
            "res/values/strings.xml" to "<string name=\"upgrade_to_pro\">Upgrade</string>".toByteArray()
        )
        try {
            val findings = ApkFeatureScanner.scan(apk)
            assertTrue(findings.any { it.category == "Facturación / compras" })
            assertTrue(findings.any { it.category == "Suscripciones" })
            assertTrue(findings.any { it.category == "Funciones Premium / Pro" })
        } finally {
            apk.delete()
        }
    }

    @Test
    fun ignoresUnrelatedEntriesAndDoesNotReportAbsentIndicators() {
        val apk = createApk(
            "assets/photo.bin" to "premium subscription".toByteArray(),
            "classes.dex" to "ordinary application string".toByteArray()
        )
        try {
            assertTrue(ApkFeatureScanner.scan(apk).isEmpty())
        } finally {
            apk.delete()
        }
    }

    private fun createApk(vararg entries: Pair<String, ByteArray>): File {
        val file = File.createTempFile("jg-hub-scan-", ".apk")
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }
}
