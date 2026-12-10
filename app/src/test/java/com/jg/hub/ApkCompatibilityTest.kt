package com.jg.hub

import com.jg.hub.core.AdbCommandBuilder
import com.jg.hub.core.ApkCompatibility
import com.jg.hub.core.ApkFileSafety
import com.jg.hub.core.PackageInventoryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Test

class ApkCompatibilityTest {
    @Test
    fun rejectsApkWithHigherMinimumSdk() {
        val result = ApkCompatibility.evaluate(26, listOf("armeabi-v7a"), 24, listOf("armeabi-v7a"))
        assertEquals(false, result.compatible)
    }

    @Test
    fun rejectsApkWithoutMatchingNativeAbi() {
        val result = ApkCompatibility.evaluate(21, listOf("arm64-v8a"), 24, listOf("armeabi-v7a"))
        assertEquals(false, result.compatible)
    }

    @Test
    fun acceptsApkWhenSdkAndAbiMatch() {
        val result = ApkCompatibility.evaluate(21, listOf("armeabi-v7a"), 24, listOf("armeabi-v7a"))
        assertEquals(true, result.compatible)
    }

    @Test
    fun acceptsApkWithoutNativeLibrariesWhenSdkMatches() {
        val result = ApkCompatibility.evaluate(24, emptyList(), 24, listOf("armeabi-v7a"))
        assertEquals(true, result.compatible)
    }

    @Test
    fun adbEndpointRejectsInvalidInput() {
        assertNull(AdbCommandBuilder.endpoint("192.168.0.5;reboot", "5555"))
        assertNull(AdbCommandBuilder.endpoint("192.168.0.5", "99999"))
        assertEquals("192.168.0.5:5555", AdbCommandBuilder.endpoint("192.168.0.5", "5555"))
    }

    @Test
    fun reportsUnknownWhenMinimumSdkIsUnavailable() {
        val result = ApkCompatibility.evaluate(-1, listOf("armeabi-v7a"), 24, listOf("armeabi-v7a"))
        assertNull(result.compatible)
    }

    @Test
    fun reportsUnknownWhenDeviceAbisAreUnavailable() {
        val result = ApkCompatibility.evaluate(21, listOf("armeabi-v7a"), 24, emptyList())
        assertNull(result.compatible)
    }

    @Test
    fun packageNameMustBeWellFormed() {
        assertEquals("com.example.app", AdbCommandBuilder.packageName("com.example.app"))
        assertNull(AdbCommandBuilder.packageName("com.example.app; reboot"))
    }

    @Test
    fun apkStreamCopyAcceptsFileWithinLimit() {
        val output = ByteArrayOutputStream()
        val copied = ApkFileSafety.copyLimited(
            ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)),
            output,
            maxBytes = 4
        )
        assertEquals(4L, copied)
        assertEquals(4, output.size())
    }

    @Test
    fun apkStreamCopyRejectsFileAboveLimit() {
        val output = ByteArrayOutputStream()
        try {
            ApkFileSafety.copyLimited(
                ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5, 6)),
                output,
                maxBytes = 5
            )
            throw AssertionError("Se esperaba rechazar el archivo que supera el límite.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("supera el límite"))
        }
        assertTrue(output.size() <= 5)
    }

    @Test
    fun packageInventoryParserExtractsPackagesFromAdbOutput() {
        val input = """
            package:/system/app/Settings/Settings.apk=com.android.settings
            package:/data/app/example/base.apk=com.example.app
            package:com.android.systemui
        """.trimIndent()

        assertEquals(
            setOf("com.android.settings", "com.example.app", "com.android.systemui"),
            PackageInventoryParser.parse(input)
        )
    }

    @Test
    fun packageInventoryParserIgnoresInvalidLinesAndRemovesDuplicates() {
        val input = """
            package:com.example.app
            package:com.example.app
            package:invalid-package
            random output
            package:/data/app/no-package.apk=
        """.trimIndent()

        assertEquals(setOf("com.example.app"), PackageInventoryParser.parse(input))
    }

    @Test
    fun packageInventoryParserReturnsEmptySetForEmptyInput() {
        assertTrue(PackageInventoryParser.parse("  ").isEmpty())
    }

    @Test
    fun apkAbiParserOnlyAcceptsKnownAbiNativeLibraryFiles() {
        val entries = listOf(
            "lib/armeabi-v7a/libexample.so",
            "lib/arm64-v8a/libexample.so",
            "lib/x86_64/libother.so",
            "lib/armeabi-v7a/README.txt",
            "lib/unknown-abi/libfake.so",
            "lib/x86/nested/libnested.so",
            "assets/lib/arm64-v8a/libnot-native.so"
        )

        assertEquals(
            setOf("armeabi-v7a", "arm64-v8a", "x86_64"),
            com.jg.hub.core.ApkAbiParser.parse(entries)
        )
    }

    @Test
    fun apkAbiParserReturnsEmptySetWhenNoNativeLibrariesExist() {
        assertTrue(
            com.jg.hub.core.ApkAbiParser.parse(
                listOf("AndroidManifest.xml", "lib/armeabi-v7a/readme.txt")
            ).isEmpty()
        )
    }

}
