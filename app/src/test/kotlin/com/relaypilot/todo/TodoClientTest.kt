package com.relaypilot.todo

import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import kotlin.concurrent.thread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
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
    fun `a load gets the tasks from the server`() {
        val requests = requestsTo("200 OK", "[$OAT_MILK]") { client ->
            assertEquals(listOf(Todo(2, "Oat milk", done = false)), runBlocking { client.todos() })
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
    fun `AC25 other error statuses and unreadable answers are failures`() {
        assertFails("500 Error", "[]") { it.todos() }
        assertFails("403 Forbidden", """{"error":"forbidden"}""") { it.todos() }
        assertFails("200 OK", "not json") { it.todos() }
        assertFails("500 Error", """{"error":"x"}""") { it.add("Oat milk") }
        assertFails("400 Bad Request", "not json") { it.add("Oat milk") }
        assertFails("201 Created", "not json") { it.add("Oat milk") }
    }

    @Test
    fun `a 400 without a text is not a refused title`() {
        for (body in listOf("", "{}", """{"error":null}""", """{"error":""}""")) {
            assertFails("400 Bad Request", body) { it.add("Oat milk") }
        }
    }

    @Test
    fun `AC26 a load without an answer fails after the time limit`() {
        assertTimesOut { it.todos() }
    }

    @Test
    fun `AC26 an add without an answer fails after the time limit`() {
        assertEquals(1, assertTimesOut { it.add("Oat milk") }.size)
    }

    @Test
    fun `AC26 the time limit is for the whole answer`() {
        // No Content-Length: with one, the JDK keeps reading in the background after disconnect().
        assertTimesOut(head = "HTTP/1.1 200 OK\r\n\r\n", drip = " ") { it.todos() }
    }

    @Test
    fun `a cancelled request ends at once`() {
        val received = CompletableDeferred<Unit>()
        var closed = false
        val answer = { connection: Socket ->
            received.complete(Unit)
            closed = connection.isClosedByClient()
        }
        requestsTo(answer) { client ->
            runBlocking {
                var failure: Throwable? = null
                val job = launch { failure = runCatching { client.todos() }.exceptionOrNull() }
                received.await()
                val took = measureTime { job.cancelAndJoin() }
                assertTrue("$took", took < 3.seconds)
                assertTrue("$failure", failure is CancellationException)
            }
        }
        assertTrue("the client closes the connection", closed)
    }

    @Test
    fun `AC16 a broken connection doesn't send the task twice`() {
        val requests = requestsTo(answer = {}) { client ->
            assertThrows(IOException::class.java) { runBlocking { client.add("Oat milk") } }
        }
        assertEquals(1, requests.size)
    }

    /** Checks that [call] fails, but not with a [TitleRefused]. */
    private fun assertFails(status: String, body: String, call: suspend (TodoClient) -> Unit) {
        requestsTo(status, body) { client ->
            val failure = assertThrows("$status $body", Exception::class.java) { runBlocking { call(client) } }
            assertTrue("$status $body: $failure", failure is IOException || failure is JSONException)
        }
    }

    /** Checks that [call] fails after the time limit and closes the connection. The server sends [head] and [drip]s. */
    private fun assertTimesOut(
        head: String = "",
        drip: String = "",
        call: suspend (TodoClient) -> Unit,
    ): List<Request> {
        var closed = false
        val answer = { connection: Socket ->
            connection.send(head)
            closed = connection.isClosedByClient(drip)
        }
        val requests = requestsTo(answer, timeLimit = 300.milliseconds) { client ->
            val took = measureTime { assertThrows(IOException::class.java) { runBlocking { call(client) } } }
            assertTrue("$took", took >= 300.milliseconds && took < 3.seconds)
        }
        assertTrue("the client closes the connection", closed)
        return requests
    }

    private fun Socket.send(text: String) = getOutputStream().write(text.toByteArray())

    /** Whether the client closes the connection within 3 s. Until then it gets a [drip] every 100 ms. */
    private fun Socket.isClosedByClient(drip: String = ""): Boolean {
        soTimeout = 100
        repeat(30) {
            try {
                send(drip)
                return getInputStream().read() == -1
            } catch (_: SocketTimeoutException) {
                // still open
            } catch (_: IOException) {
                return true
            }
        }
        return false
    }

    private class Request(val head: List<String>, val body: String)

    private fun requestsTo(status: String, body: String, use: (TodoClient) -> Unit): List<Request> {
        val answer = "HTTP/1.1 $status\r\nContent-Length: ${body.toByteArray().size}\r\n\r\n$body"
        return requestsTo({ it.send(answer) }, use = use)
    }

    /** The requests that a server got during [use]. It lets [answer] answer every connection and closes it. */
    private fun requestsTo(
        answer: (Socket) -> Unit,
        timeLimit: Duration = 10.seconds,
        use: (TodoClient) -> Unit,
    ): List<Request> {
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
                    answer(it)
                }
            }
        }
        socket.use { use(TodoClient("http://127.0.0.1:${it.localPort}", timeLimit)) }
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
