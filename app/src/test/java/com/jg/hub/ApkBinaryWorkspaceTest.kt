package com.jg.hub

import com.jg.hub.core.ApkBinaryWorkspace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkBinaryWorkspaceTest {
    @Test
    fun extractsApkToPrivateWorkspaceAndPreservesOriginal() {
        val root = createTempDir(prefix = "jg_workspace_test_")
        val apk = File(root, "sample.apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(byteArrayOf(4, 5, 6))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("lib/armeabi-v7a/libsample.so"))
            zip.write(byteArrayOf(7, 8))
            zip.closeEntry()
        }
        try {
            val result = ApkBinaryWorkspace.prepare(apk, root)
            assertTrue(result.hasManifest)
            assertEquals(listOf("classes.dex"), result.dexFiles)
            assertEquals(listOf("lib/armeabi-v7a/libsample.so"), result.nativeLibraries)
            assertTrue(File(result.workspacePath, "original.apk").isFile)
            assertTrue(File(result.workspacePath, "extracted/AndroidManifest.xml").isFile)
            assertEquals(64, result.originalSha256.length)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsZipSlipEntry() {
        val root = createTempDir(prefix = "jg_workspace_slip_")
        val apk = File(root, "bad.apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("../escape.txt"))
            zip.write(byteArrayOf(1))
            zip.closeEntry()
        }
        try {
            val error = runCatching { ApkBinaryWorkspace.prepare(apk, root) }.exceptionOrNull()
            assertTrue(error != null)
            assertTrue(!File(root.parentFile, "escape.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
