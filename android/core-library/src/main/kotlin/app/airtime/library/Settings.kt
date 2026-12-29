package app.airtime.library

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store: DataStore<Preferences> by preferencesDataStore("settings")

data class Choices(
    /** Open the last source when the app starts. Off after install. */
    val autoLaunch: Boolean = false,
    val lastSource: Long? = null,
    /** Play the focused channel in a small window on the Live page. */
    val preview: Boolean = true,
    val reducedMotion: Boolean = false,
    /** The Free channels card was added once. If the user removes it, it stays removed. */
    val freeAdded: Boolean = false,
)

class Settings(context: Context) {
    private val store = context.applicationContext.store

    val choices: Flow<Choices> = store.data.map { p ->
        Choices(p[AUTO] ?: false, p[LAST], p[PREVIEW] ?: true, p[MOTION] ?: false, p[FREE] ?: false)
    }

    suspend fun now() = choices.first()
    suspend fun setAutoLaunch(on: Boolean) = set(AUTO, on)
    suspend fun setPreview(on: Boolean) = set(PREVIEW, on)
    suspend fun setReducedMotion(on: Boolean) = set(MOTION, on)
    suspend fun setFreeAdded(added: Boolean = true) = set(FREE, added)
    suspend fun setLastSource(id: Long) = set(LAST, id)

    /** The stream format that worked last for a source, "ts" or "m3u8". */
    suspend fun format(sourceId: Long): String? = store.data.first()[stringPreferencesKey("format_$sourceId")]
    suspend fun setFormat(sourceId: Long, format: String) = set(stringPreferencesKey("format_$sourceId"), format)

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) { store.edit { it[key] = value } }

    private companion object {
        val AUTO = booleanPreferencesKey("auto_launch")
        val LAST = longPreferencesKey("last_source")
        val PREVIEW = booleanPreferencesKey("preview")
        val MOTION = booleanPreferencesKey("reduced_motion")
        val FREE = booleanPreferencesKey("free_added")
    }
}
