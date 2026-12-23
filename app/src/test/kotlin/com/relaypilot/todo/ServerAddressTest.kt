package com.relaypilot.todo

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerAddressTest {
    @Test
    fun `AC2 without a setting the address is localhost 8090`() =
        assertEquals("http://localhost:8090", BuildConfig.SERVER_URL)

    @Test
    fun `AC2 a debug build takes the address from the start intent`() =
        assertEquals("http://localhost:18090", serverAddress("http://localhost:8090", "http://localhost:18090", debug = true))

    @Test
    fun `AC2 a release build ignores the start intent`() =
        assertEquals("http://localhost:8090", serverAddress("http://localhost:8090", "http://localhost:18090", debug = false))

    @Test
    fun `AC2 without an extra the built address counts`() =
        assertEquals("http://localhost:9000", serverAddress("http://localhost:9000", null, debug = true))
}
