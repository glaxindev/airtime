package app.airtime.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import okhttp3.Call
import okhttp3.EventListener
import java.io.IOException

/** Tracks every request until its last byte or its end, so a new stream never overlaps the old one. */
internal class OpenConnections : EventListener() {
    private val calls = MutableStateFlow<Set<Call>>(emptySet())

    override fun callStart(call: Call) = calls.update { it + call }
    override fun callEnd(call: Call) = calls.update { it - call }
    override fun callFailed(call: Call, ioe: IOException) = calls.update { it - call }

    fun cancelAll() = calls.value.forEach { it.cancel() }

    suspend fun awaitNone() {
        calls.first { it.isEmpty() }
    }
}
