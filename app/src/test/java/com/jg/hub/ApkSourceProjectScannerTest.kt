package com.jg.hub

import com.jg.hub.core.ApkSourceProjectScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkSourceProjectScannerTest {
    @Test
    fun readsGradleManifestAndSourceCompatibilityHints() {
        val zip = createZip(
            "Demo/app/build.gradle.kts" to """
                android {
                    namespace = "com.example.demo"
                    compileSdk = 35
                    defaultConfig {
                        applicationId = "com.example.demo"
                        minSdk = 26
                        targetSdk = 35
                    }
                }
                dependencies {
                    implementation("androidx.core:core-ktx:1.15.0")
                }
            """.trimIndent(),
            "Demo/app/src/main/AndroidManifest.xml" to """<manifest package="com.example.demo" />""",
            "Demo/app/src/main/java/com/example/MainActivity.kt" to """
                class MainActivity {
                    fun setup() {
                        NotificationChannel("id", "name", 3)
                        PictureInPictureParams.Builder()
                    }
                }
            """.trimIndent()
        )
        try {
            val report = ApkSourceProjectScanner.scan(zip)
            assertEquals(listOf("26"), report.minSdkValues)
            assertEquals(listOf("35"), report.compileSdkValues)
            assertEquals(listOf("35"), report.targetSdkValues)
            assertTrue(report.dependencies.contains("androidx.core:core-ktx:1.15.0"))
            assertEquals(1, report.detectedApiReferences["NotificationChannel"])
            assertEquals(1, report.detectedApiReferences["PictureInPictureParams"])
            assertEquals(1, report.sourceFileCount)
        } finally {
            zip.delete()
        }
    }

    private fun createZip(vararg entries: Pair<String, String>): File {
        val file = File.createTempFile("jg-source-project-", ".zip")
        ZipOutputStream(file.outputStream()).use { output ->
            entries.forEach { (name, content) ->
                output.putNextEntry(ZipEntry(name))
                output.write(content.toByteArray())
                output.closeEntry()
            }
        }
        return file
    }
}
