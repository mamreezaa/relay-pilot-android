package com.relaypilot.todo

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

data class Todo(val id: Int, val title: String, val done: Boolean)

/** Throws a `JSONException` when [json] isn't a list of tasks. */
fun parseTodos(json: String): List<Todo> {
    val array = JSONArray(json)
    return List(array.length()) {
        val todo = array.getJSONObject(it)
        Todo(todo.getInt("id"), todo.getString("title"), todo.getBoolean("done"))
    }
}

class TodoClient(private val serverUrl: String) {
    suspend fun todos(): List<Todo> = withContext(Dispatchers.IO) {
        val connection = URL("$serverUrl/todos").openConnection() as HttpURLConnection
        try {
            // A kept connection can fail after the server has restarted.
            connection.setRequestProperty("Connection", "close")
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("GET /todos answered $status")
            parseTodos(connection.inputStream.bufferedReader().readText())
        } finally {
            connection.disconnect()
        }
    }
}
