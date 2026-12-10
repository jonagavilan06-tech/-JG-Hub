package com.jg.hub

import com.jg.hub.core.ApkBinaryWorkspace
import com.jg.hub.core.ApkDexStructureReport
import com.jg.hub.core.ApkUniversalModificationPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkUniversalModificationPlannerTest {
    @Test
    fun conventionalApkGetsGenericReadinessReportWithoutPretendingToPatch() {
        val apk = createApk()
        try {
            val workspace = ApkBinaryWorkspace.prepare(apk, createTempDir())
            val dex = ApkDexStructureReport(1, 1, 1, 1, 2, 1, emptyList(), emptyList(), false)
            val result = ApkUniversalModificationPlanner.assess(
                apk, workspace, dex, 24, listOf("armeabi-v7a")
            )
            assertTrue(result.inspectionComplete)
            assertTrue(result.requiresNewSignature)
            assertFalse(result.safeAutomaticPatchAvailable)
            assertTrue(result.blockers.isEmpty())
        } finally {
            apk.delete()
        }
    }

    @Test
    fun splitApkIsBlockedForSingleFileRebuild() {
        val apk = createApk(includeSplit = true)
        try {
            val workspace = ApkBinaryWorkspace.prepare(apk, createTempDir())
            val result = ApkUniversalModificationPlanner.assess(
                apk, workspace, null, 24, listOf("armeabi-v7a")
            )
            assertTrue(result.blockers.any { it.contains("divididos") })
            assertFalse(result.inspectionComplete)
        } finally {
            apk.delete()
        }
    }

    private fun createApk(includeSplit: Boolean = false): File {
        val file = File.createTempFile("jg-universal-", ".apk")
        ZipOutputStream(file.outputStream()).use { zip ->
            listOf("AndroidManifest.xml", "resources.arsc", "classes.dex").forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(byteArrayOf(1, 2, 3, 4))
                zip.closeEntry()
            }
            if (includeSplit) {
                zip.putNextEntry(ZipEntry("toc.pb"))
                zip.write(byteArrayOf(1))
                zip.closeEntry()
            }
        }
        return file
    }
}
