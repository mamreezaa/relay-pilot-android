package com.relaypilot.todo

/** Name of the string extra that gives a debug build another server address. */
const val SERVER_URL_EXTRA = "serverUrl"

fun serverAddress(built: String, extra: String?, debug: Boolean): String =
    if (debug && extra != null) extra else built
