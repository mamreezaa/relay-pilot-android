package com.relaypilot.todo

import android.net.Uri
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.rules.ExternalResource

private const val HELPER = "http://localhost:18091"

data class Answer(val status: Int, val body: String = "")

/** Gives a test its own copies of the real server. The helper in testserver/ runs them on the computer. */
class TestServer : ExternalResource() {
    override fun before() = reset()

    override fun after() = reset()

    /**
     * Starts an empty server behind [devicePort]; one that ran there before is ended. The server gets each [slow]
     * request, such as `GET /todos`, only after 3 seconds. It never gets a [silent] or [faked] one: the first stays
     * without an answer, and the helper answers the second itself. All this includes the test's own requests.
     */
    fun start(
        devicePort: Int = 18090,
        count: Boolean = false,
        slow: String? = null,
        silent: String? = null,
        faked: Pair<String, Answer>? = null,
    ): Running {
        val path = Uri.Builder().path("/start")
            .appendQueryParameter("port", "$devicePort")
            .appendQueryParameter("count", "$count")
            .appendQueryParameter("slow", slow.orEmpty())
            .appendQueryParameter("silent", silent.orEmpty())
        faked?.let { (request, answer) ->
            path.appendQueryParameter("faked", request)
                .appendQueryParameter("status", "${answer.status}")
                .appendQueryParameter("body", answer.body)
        }
        return Running("http://localhost:$devicePort", JSONObject(askHelper("POST", "$path")).getInt("port"))
    }

    /** Ends the server behind [devicePort], as when a person stops theirs: a connection then closes without an answer. */
    fun stop(devicePort: Int = 18090) {
        askHelper("POST", "/stop?port=$devicePort")
    }

    private fun reset() {
        askHelper("POST", "/reset")
    }

    class Running(val url: String, val hostPort: Int) {
        /** Returns the id of the new task. */
        fun add(title: String, groupId: Int? = null): Int =
            create("/todos", JSONObject().put("title", title).put("groupId", groupId))

        /** Returns the id of the new group. */
        fun addGroup(name: String): Int = create("/groups", JSONObject().put("name", name))

        fun complete(id: Int) {
            request("POST", "$url/todos/$id/complete")
        }

        fun todos(): String = request("GET", "$url/todos")

        /** How often the server got [request], such as `GET /todos`. Needs a start with `count = true` or a special request. */
        fun count(request: String): Int =
            askHelper("GET", "/count?port=${URL(url).port}&request=${Uri.encode(request)}").toInt()

        private fun create(path: String, body: JSONObject): Int =
            JSONObject(request("POST", url + path, body.toString())).getInt("id")
    }
}

private fun askHelper(method: String, path: String): String =
    try {
        request(method, HELPER + path)
    } catch (e: ConnectException) {
        throw AssertionError(
            "The test server helper can't be reached at $HELPER. " +
                "`./gradlew connectedDebugAndroidTest` starts it, see the README.",
            e,
        )
    }

private fun request(method: String, url: String, body: String? = null): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.requestMethod = method
    // The server behind a port changes, so no connection may be used twice.
    connection.setRequestProperty("Connection", "close")
    connection.connectTimeout = 5_000
    // Longer than the helper's own time limits together, so that its message arrives.
    connection.readTimeout = 60_000
    if (body != null) {
        connection.doOutput = true
        connection.outputStream.use { it.write(body.toByteArray()) }
    }
    val status = connection.responseCode
    val stream = if (status < 400) connection.inputStream else connection.errorStream
    val answer = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    if (status >= 400) throw AssertionError("$method $url answered $status: $answer")
    return answer
}
