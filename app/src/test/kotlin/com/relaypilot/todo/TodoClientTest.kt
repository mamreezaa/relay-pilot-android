package com.relaypilot.todo

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TodoClientTest {
    @Test
    fun `AC4 tasks keep the server's order`() {
        val body = """
            [{"id":1,"title":"Buy milk","done":false,"groupId":null},
             {"id":2,"title":"Call mum","done":true,"groupId":null},
             {"id":3,"title":"Eggs","done":false,"groupId":1}]
        """
        val expected = listOf(
            Todo(1, "Buy milk", done = false),
            Todo(2, "Call mum", done = true),
            Todo(3, "Eggs", done = false),
        )
        assertEquals(expected, parseTodos(body))
    }

    @Test
    fun `AC4 titles stay exactly as the server has them`() {
        val body = """[{"id":1,"title":"<b>\"Käse\" & 🥛</b>","done":false,"groupId":null}]"""
        assertEquals("""<b>"Käse" & 🥛</b>""", parseTodos(body).single().title)
    }

    @Test
    fun `a task without title or done makes the answer unreadable`() {
        assertThrows(JSONException::class.java) { parseTodos("""[{"id":1,"done":false}]""") }
        assertThrows(JSONException::class.java) { parseTodos("""[{"id":1,"title":"Buy milk"}]""") }
    }

    @Test
    fun `an error status is a failure, also with a readable body`() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { socket ->
            var request = emptyList<String>()
            val server = thread {
                socket.accept().use {
                    request = it.getInputStream().bufferedReader().lineSequence().takeWhile(String::isNotEmpty).toList()
                    it.getOutputStream().write("HTTP/1.1 500 Error\r\nContent-Length: 2\r\n\r\n[]".toByteArray())
                }
            }
            val client = TodoClient("http://127.0.0.1:${socket.localPort}")
            assertThrows(IOException::class.java) { runBlocking { client.todos() } }
            server.join()
            assertEquals("GET /todos HTTP/1.1", request.first())
            assertTrue("$request", "Connection: close" in request)
        }
    }
}
