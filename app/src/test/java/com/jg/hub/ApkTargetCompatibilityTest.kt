package com.jg.hub

import com.jg.hub.core.ApkTargetCompatibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkTargetCompatibilityTest {
    @Test
    fun includesAndroidVersionsFromFiveThroughSixteen() {
        assertEquals(21, ApkTargetCompatibility.releases.first().api)
        assertEquals(36, ApkTargetCompatibility.releases.last().api)
        assertEquals("Android 5.0 Lollipop", ApkTargetCompatibility.releaseFor(21)?.label)
        assertEquals("Android 16", ApkTargetCompatibility.releaseFor(36)?.label)
    }

    @Test
    fun acceptsDesiredApiWhenDeclaredMinimumSdkAllowsInstallation() {
        val plan = ApkTargetCompatibility.evaluate(21, 35, 24)
        assertTrue(plan.installGatePassed)
        assertTrue(plan.status.contains("no bloquea"))
        assertTrue(plan.targetSdkExplanation.contains("no es el Android máximo"))
    }

    @Test
    fun rejectsDesiredApiBelowDeclaredMinimumSdk() {
        val plan = ApkTargetCompatibility.evaluate(24, 28, 21)
        assertFalse(plan.installGatePassed)
        assertTrue(plan.status.contains("bloquea"))
        assertTrue(plan.explanation.contains("Cambiar solo el manifiesto"))
    }

    @Test
    fun unknownMinimumSdkDoesNotClaimCompatibility() {
        val plan = ApkTargetCompatibility.evaluate(-1, 35, 24)
        assertFalse(plan.installGatePassed)
        assertTrue(plan.status.contains("No se pudo leer"))
    }

    @Test
    fun unknownAndroidApiIsNotAccepted() {
        assertNotNull(ApkTargetCompatibility.releaseFor(21))
        assertEquals(null, ApkTargetCompatibility.releaseFor(20))
    }
}
