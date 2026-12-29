package app.airtime.tv

import app.airtime.database.SourceRow
import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.Problem
import app.airtime.model.SourceException
import app.airtime.model.SourceKind
import app.airtime.model.parseAddress
import java.io.InputStream

/** What the user filled in, here or on a phone. */
class Draft(val name: String, val server: String = "", val login: Login? = null, val link: String? = null, val file: (() -> InputStream)? = null)

/**
 * Checks a source and saves it. A login is checked before anything is saved. A playlist is read at once, and taken away again when it
 * holds nothing. Throws [SourceException] with the reason. [onCount] hears how many items were read so far.
 */
suspend fun AppModel.addSource(draft: Draft, edit: SourceRow? = null, onCount: (Int) -> Unit = {}): SourceRow {
    val address = parseAddress(draft.link ?: draft.server)
    if (address == null && draft.file == null && !(edit?.kind == SourceKind.M3u && draft.link == null)) throw SourceException(Problem.NotFound)
    val name = draft.name.trim().ifEmpty { address?.server?.substringAfter("://")?.substringBefore(':')?.removePrefix("www.") ?: context.getString(R.string.kind_playlist) }
    val id = when {
        draft.login != null -> if (edit != null) edit.id.also { repo.changeXtream(it, name, address!!.server, draft.login) } else repo.addXtream(name, address!!.server, draft.login)
        edit != null -> edit.id.also { repo.changePlaylist(it, name, draft.link); if (draft.link != null) repo.refresh(it, ItemType.Live, onCount) }
        else -> {
            val made = if (draft.file != null) repo.addFile(name, draft.file) else repo.addPlaylist(name, draft.link!!)
            var good = false
            try { repo.refresh(made, ItemType.Live, onCount); good = true } finally { if (!good) kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { repo.remove(made) } }
            made
        }
    }
    return db.sources().get(id)!!
}
