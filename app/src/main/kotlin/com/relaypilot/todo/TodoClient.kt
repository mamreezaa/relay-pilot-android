package com.relaypilot.todo

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

data class Todo(val id: Int, val title: String, val done: Boolean)

/** The server doesn't accept a title. [message] is its text for the user. */
class TitleRefused(override val message: String) : Exception(message)

/** Throws a `JSONException` when [json] isn't a list of tasks. */
fun parseTodos(json: String): List<Todo> {
    val array = JSONArray(json)
    return List(array.length()) { todo(array.getJSONObject(it)) }
}

private fun todo(json: JSONObject) = Todo(json.getInt("id"), json.getString("title"), json.getBoolean("done"))

/** A request without a complete answer within [timeLimit] fails with an [IOException]. */
class TodoClient(private val serverUrl: String, private val timeLimit: Duration = 10.seconds) {
    suspend fun todos(): List<Todo> = request { connection ->
        val status = connection.responseCode
        if (status != HttpURLConnection.HTTP_OK) throw IOException("GET /todos answered $status")
        parseTodos(connection.inputStream.bufferedReader().readText())
    }

    /** Throws [TitleRefused] when the server doesn't accept [title]. */
    suspend fun add(title: String): Todo = request { connection ->
        val body = JSONObject().put("title", title).toString().toByteArray()
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        // Without this, a POST is silently sent again when the connection breaks before the answer.
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        when (val status = connection.responseCode) {
            HttpURLConnection.HTTP_CREATED -> todo(JSONObject(connection.inputStream.bufferedReader().readText()))
            HttpURLConnection.HTTP_BAD_REQUEST -> {
                val answer = connection.errorStream?.bufferedReader()?.readText().orEmpty()
                // Not getString: Android's turns a null into the text "null".
                val error = JSONObject(answer).opt("error") as? String
                if (error.isNullOrBlank()) throw IOException("POST /todos answered 400 without a text")
                throw TitleRefused(error)
            }
            else -> throw IOException("POST /todos answered $status")
        }
    }

    private suspend fun <T : Any> request(exchange: (HttpURLConnection) -> T): T {
        val connection = URL("$serverUrl/todos").openConnection() as HttpURLConnection
        // A kept connection can fail after the server has restarted.
        connection.setRequestProperty("Connection", "close")
        // These limit only the connecting and each read. They end a thread that disconnect() misses.
        connection.connectTimeout = timeLimit.inWholeMilliseconds.toInt()
        connection.readTimeout = timeLimit.inWholeMilliseconds.toInt()
        // Not withTimeout: its exception counts as a cancellation, not as a failure.
        return withTimeoutOrNull(timeLimit) {
            // The exchange blocks its thread and can't be cancelled, so nothing here waits for it.
            suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation { connection.disconnect() }
                Dispatchers.IO.asExecutor().execute {
                    // Before the exchange has started, disconnect() does nothing.
                    if (!continuation.isActive) return@execute
                    val result = runCatching { exchange(connection) }
                    connection.disconnect()
                    continuation.resumeWith(result)
                }
            }
        } ?: throw IOException("No answer within $timeLimit")
    }
}
