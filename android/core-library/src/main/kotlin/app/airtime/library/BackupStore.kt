package app.airtime.library

import app.airtime.database.CategoryChoiceRow
import app.airtime.database.FavouriteRow
import app.airtime.database.HiddenItemRow
import app.airtime.database.ItemKey
import app.airtime.database.ProgressRow
import app.airtime.database.SourceRow
import app.airtime.model.Backup
import app.airtime.model.BackupException
import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.SourceKind
import app.airtime.model.int
import app.airtime.model.long
import app.airtime.model.obj
import app.airtime.model.parseAddress
import app.airtime.model.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Writes and reads the one encrypted file described in shared/backup.schema.json. */
class BackupStore(private val repo: LibraryRepository, private val settings: Settings, private val freeChannels: Boolean = true) {
    private val db = repo.db
    private val ItemType.code get() = name.lowercase()
    private fun type(code: String?) = ItemType.entries.firstOrNull { it.code == code }

    suspend fun create(passphrase: String): String = withContext(Dispatchers.Default) { Backup.seal(content(), passphrase) }

    private suspend fun content(): String {
        val sources = db.sources().all().first()
        val choices = settings.now()
        return buildJsonObject {
            put("created", System.currentTimeMillis() / 1000)
            putJsonObject("settings") { put("autoLaunch", choices.autoLaunch); put("preview", choices.preview); put("reducedMotion", choices.reducedMotion) }
            putJsonArray("sources") { for (s in sources) addJsonObject { source(s) } }
        }.toString()
    }

    private suspend fun JsonObjectBuilder.source(s: SourceRow) {
        put("kind", s.kind.name.lowercase())
        put("name", s.name)
        put("holdNew", s.holdNew)
        if (s.kind == SourceKind.Xtream) {
            put("server", s.address)
            repo.login(s)?.let { put("username", it.username); put("password", it.password) }
        } else {
            // A playlist that came from a file is not in the backup. Its favourites are.
            repo.link(s)?.takeIf { !it.startsWith("file:") }?.let { put("link", it) }
        }
        fun JsonObjectBuilder.key(k: ItemKey, clean: String) { put("type", k.type.code); put("id", k.providerId); put("cleanName", clean) }
        val favourites = db.user().favourites(s.id).first()
        putJsonArray("favourites") { for (f in favourites) addJsonObject { key(f.key, f.cleanName); put("name", f.name); put("position", f.position) } }
        val progress = db.user().allProgress(s.id)
        putJsonArray("progress") {
            for (p in progress) addJsonObject {
                key(p.key, p.cleanName)
                put("episodeId", p.episodeId); put("seconds", p.seconds); put("length", p.length); put("watched", p.watched); put("updated", p.updated)
            }
        }
        val categories = db.user().allChoices(s.id)
        putJsonArray("categories") {
            for (c in categories) addJsonObject { put("type", c.type.code); put("id", c.categoryId); c.hidden?.let { put("hidden", it) }; put("pinned", c.pinned); c.position?.let { put("position", it) } }
        }
        val hidden = db.user().allHidden(s.id)
        putJsonArray("hidden") { for (h in hidden) addJsonObject { key(h.key, h.cleanName) } }
    }

    /** Adds what is in the file to what is here. A source that already exists is updated, not doubled. Returns how many sources it held. */
    suspend fun restore(file: String, passphrase: String): Int {
        val root = withContext(Dispatchers.Default) {
            try { Json.parseToJsonElement(Backup.open(file, passphrase)) as JsonObject } catch (e: BackupException) { throw e } catch (_: Exception) { throw BackupException(false) }
        }
        val sources = (root["sources"] as? JsonArray ?: throw BackupException(false)).filterIsInstance<JsonObject>()
        root.obj("settings")?.let { s ->
            settings.setAutoLaunch(s.text("autoLaunch") == "true")
            settings.setPreview(s.text("preview") != "false")
            settings.setReducedMotion(s.text("reducedMotion") == "true")
        }
        return sources.count { restoreSource(it) }
    }

    private suspend fun restoreSource(s: JsonObject): Boolean {
        val kind = SourceKind.entries.firstOrNull { it.name.equals(s.text("kind"), ignoreCase = true) } ?: return false
        if (kind == SourceKind.Free && !freeChannels) return false // The Google Play build has none.
        val name = s.text("name") ?: return false
        val login = s.text("username")?.let { u -> s.text("password")?.let { Login(u, it) } }
        val link = if (kind == SourceKind.Free) FREE_CHANNELS else s.text("link")
        val address = (if (kind == SourceKind.Xtream) s.text("server") else link)?.let { parseAddress(it)?.server } ?: ""
        val same = db.sources().all().first().firstOrNull { old ->
            old.kind == kind && when (kind) {
                SourceKind.Free -> true
                SourceKind.Xtream -> old.address == address && repo.login(old)?.username == login?.username
                SourceKind.M3u -> if (link == null) old.name == name else repo.link(old) == link
            }
        }
        if (same == null && if (kind == SourceKind.Xtream) login == null else link == null) return false
        val id = same?.id ?: db.sources().add(SourceRow(kind = kind, name = name, address = address, secret = if (login != null) repo.seal(login) else repo.seal(link!!), holdNew = s.text("holdNew") == "true"))
        fun list(key: String) = (s[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        fun key(o: JsonObject) = ItemKey(id, type(o.text("type")) ?: ItemType.Live, o.text("id").orEmpty())
        db.write {
            val now = System.currentTimeMillis()
            list("favourites").forEach { db.user().addFavourite(FavouriteRow(key(it), it.text("name") ?: it.text("cleanName").orEmpty(), it.text("cleanName").orEmpty(), null, it.int("position") ?: 0, now)) }
            list("progress").forEach { db.user().saveProgress(ProgressRow(key(it), it.text("episodeId").orEmpty(), it.text("cleanName").orEmpty(), it.int("seconds") ?: 0, it.int("length") ?: 0, it.text("watched") == "true", it.long("updated") ?: now)) }
            list("categories").forEach { db.user().chooseCategory(CategoryChoiceRow(id, type(it.text("type")) ?: ItemType.Live, it.text("id").orEmpty(), it.text("hidden")?.toBoolean(), it.text("pinned") == "true", it.int("position"))) }
            list("hidden").forEach { db.user().hide(HiddenItemRow(key(it), it.text("cleanName").orEmpty())) }
        }
        return true
    }
}
