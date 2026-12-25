package com.relaypilot.todo

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TestServerTest {
    @get:Rule
    val server = TestServer()

    @Test
    fun testAC39EveryStartGivesAnEmptyServerOnAPortOtherThan8090() {
        val first = server.start()
        assertNotEquals(8090, first.hostPort)
        assertEquals("[]", first.todos())
        first.add("Buy milk")
        assertEquals("[]", server.start().todos())
    }

    @Test
    fun testAC39TheProxyCountsRequests() {
        val running = server.start(count = true)
        running.todos()
        running.todos()
        running.add("Buy milk")
        assertEquals(2, running.count("GET /todos"))
        assertEquals(1, running.count("POST /todos"))
    }
}
