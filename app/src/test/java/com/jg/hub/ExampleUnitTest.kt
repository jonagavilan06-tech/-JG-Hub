package com.jg.hub

import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun appIdIsStable() {
        assertEquals("com.jg.hub", BuildConfig.APPLICATION_ID)
    }
}
