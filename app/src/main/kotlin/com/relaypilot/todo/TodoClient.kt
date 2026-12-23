package com.relaypilot.todo

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

class TodoClient(private val serverUrl: String) {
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
                throw if (error == null) IOException("POST /todos answered 400 without a text") else TitleRefused(error)
            }
            else -> throw IOException("POST /todos answered $status")
        }
    }

    private suspend fun <T> request(exchange: (HttpURLConnection) -> T): T = withContext(Dispatchers.IO) {
        val connection = URL("$serverUrl/todos").openConnection() as HttpURLConnection
        try {
            // A kept connection can fail after the server has restarted.
            connection.setRequestProperty("Connection", "close")
            exchange(connection)
        } finally {
            connection.disconnect()
        }
    }
}
