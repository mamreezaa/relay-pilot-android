package com.relaypilot.todo

import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.json.JSONException
import org.json.JSONObject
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
        val requests = requestsTo("500 Error", "[]") { client ->
            assertThrows(IOException::class.java) { runBlocking { client.todos() } }
        }
        val head = requests.single().head
        assertEquals("GET /todos HTTP/1.1", head.first())
        assertTrue("$head", "Connection: close" in head)
    }

    @Test
    fun `AC14 the title is sent as JSON`() {
        val requests = requestsTo("201 Created", OAT_MILK) { client ->
            assertEquals(Todo(2, "Oat milk", done = false), runBlocking { client.add("Oat milk") })
        }
        val request = requests.single()
        assertEquals("POST /todos HTTP/1.1", request.head.first())
        assertEquals("""{"title":"Oat milk"}""", request.body)
        assertTrue("${request.head}", "Connection: close" in request.head)
    }

    @Test
    fun `a title keeps its special characters`() {
        val title = """<b>"Käse" & 🥛</b>"""
        val requests = requestsTo("201 Created", OAT_MILK) { client -> runBlocking { client.add(title) } }
        assertEquals(title, JSONObject(requests.single().body).getString("title"))
    }

    @Test
    fun `AC17 a refused title gives the server's text`() {
        requestsTo("400 Bad Request", """{"error":"title must be 1-200 characters"}""") { client ->
            val refused = assertThrows(TitleRefused::class.java) { runBlocking { client.add("a".repeat(201)) } }
            assertEquals("title must be 1-200 characters", refused.message)
        }
    }

    @Test
    fun `another error status is not a refused title`() {
        requestsTo("500 Error", """{"error":"x"}""") { client ->
            assertThrows(IOException::class.java) { runBlocking { client.add("Oat milk") } }
        }
    }

    @Test
    fun `a 400 without a readable text is not a refused title`() {
        for (body in listOf("not json", "", "{}", """{"error":null}""")) {
            requestsTo("400 Bad Request", body) { client ->
                val failure = assertThrows(Exception::class.java) { runBlocking { client.add("Oat milk") } }
                assertTrue("$body: $failure", failure is IOException || failure is JSONException)
            }
        }
    }

    @Test
    fun `AC16 a broken connection doesn't send the task twice`() {
        val requests = requestsTo(answer = "") { client ->
            assertThrows(IOException::class.java) { runBlocking { client.add("Oat milk") } }
        }
        assertEquals(1, requests.size)
    }

    private class Request(val head: List<String>, val body: String)

    private fun requestsTo(status: String, body: String, use: (TodoClient) -> Unit): List<Request> =
        requestsTo("HTTP/1.1 $status\r\nContent-Length: ${body.toByteArray().size}\r\n\r\n$body", use)

    /** The requests that a server got during [use]. It gives every connection the same [answer] and closes it. */
    private fun requestsTo(answer: String, use: (TodoClient) -> Unit): List<Request> {
        val requests = mutableListOf<Request>()
        val socket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val server = thread {
            while (true) {
                val connection = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break // closed: the test is over
                }
                connection.use {
                    requests += read(it.getInputStream())
                    it.getOutputStream().write(answer.toByteArray())
                }
            }
        }
        socket.use { use(TodoClient("http://127.0.0.1:${it.localPort}")) }
        server.join()
        return requests
    }

    private fun read(input: InputStream): Request {
        // In Latin-1 a character is a byte, which is what Content-Length counts.
        val reader = input.bufferedReader(Charsets.ISO_8859_1)
        val head = generateSequence(reader::readLine).takeWhile(String::isNotEmpty).toList()
        val length = head.firstOrNull { it.startsWith("Content-Length: ") }?.substringAfter(": ")?.toInt() ?: 0
        return Request(head, ByteArray(length) { reader.read().toByte() }.decodeToString())
    }

    private companion object {
        const val OAT_MILK = """{"id":2,"title":"Oat milk","done":false,"groupId":null}"""
    }
}
