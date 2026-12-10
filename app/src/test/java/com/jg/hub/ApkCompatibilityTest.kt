package com.jg.hub

import com.jg.hub.core.AdbCommandBuilder
import com.jg.hub.core.ApkCompatibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
}
