package app.airtime.check

import android.content.Context
import org.json.JSONObject

data class Stream(
    val id: String, val name: String, val group: String, val live: Boolean,
    val video: String, val audio: String, private val url: String?, private val clip: String?,
) {
    val usesTestServer get() = url?.startsWith("{server}") == true
    fun address(server: String) = clip?.let { "asset:///clips/$it" } ?: url!!.replace("{server}", server)
}

fun loadStreams(context: Context): List<Stream> {
    val list = JSONObject(context.assets.open("streams.json").bufferedReader().readText()).getJSONArray("streams")
    return List(list.length()) { list.getJSONObject(it) }.map { s ->
        Stream(
            s.getString("id"), s.getString("name"), s.getString("group"), s.getBoolean("live"),
            s.getString("video"), s.getString("audio"), s.optString("url").ifEmpty { null }, s.optString("clip").ifEmpty { null },
        )
    }
}
