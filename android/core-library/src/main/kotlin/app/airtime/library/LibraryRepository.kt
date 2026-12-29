package app.airtime.library

import androidx.room.withTransaction
import app.airtime.database.AirtimeDatabase
import app.airtime.database.CategoryChoiceRow
import app.airtime.database.FavouriteRow
import app.airtime.database.HiddenItemRow
import app.airtime.database.ItemRow
import app.airtime.database.ProgressRow
import app.airtime.database.RecentRow
import app.airtime.database.SourceRow
import app.airtime.model.Account
import app.airtime.model.AccountStatus
import app.airtime.model.Details
import app.airtime.model.Episode
import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.Problem
import app.airtime.model.Programme
import app.airtime.model.SavedKey
import app.airtime.model.Series
import app.airtime.model.SourceException
import app.airtime.model.SourceKind
import app.airtime.model.cleanName
import app.airtime.model.fillLogin
import app.airtime.model.findSaved
import app.airtime.model.liveFormats
import app.airtime.model.parseAddress
import app.airtime.model.xtreamLink
import app.airtime.network.Http
import app.airtime.network.XtreamClient
import app.airtime.network.unzipped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import app.airtime.model.text
import java.io.File
import java.io.InputStream

const val FREE_CHANNELS = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"

internal suspend fun <T> AirtimeDatabase.write(block: suspend () -> T): T = withTransaction { block() }

data class Started(val item: ItemRow, val progress: ProgressRow)

/** Links to try in order, with the headers some playlists need. */
data class Playable(val urls: List<String>, val userAgent: String?, val referrer: String?)

/** [files] keeps playlists that were added from a file. */
class LibraryRepository(val db: AirtimeDatabase, private val http: Http = Http(), private val secrets: SecretBox = SecretBox(), private val files: File? = null) {
    val importer = Importer(db)

    /** Checks the login before saving anything. Expired and blocked accounts are refused with the reason. */
    suspend fun addXtream(name: String, server: String, login: Login): Long {
        val account = usable(server, login)
        return db.sources().add(SourceRow(kind = SourceKind.Xtream, name = name, address = server, secret = seal(login), position = nextPlace())).also { save(it, account) }
    }

    /** A new address or password for the same source. Favourites and progress stay, and find their channels again by id or name. */
    suspend fun changeXtream(sourceId: Long, name: String, server: String, login: Login) {
        val account = usable(server, login)
        val old = source(sourceId)
        db.sources().update(SourceRow(old.id, old.kind, name, server, seal(login), old.position, old.lastRefresh, null, lastCategory = old.lastCategory, lastChannel = old.lastChannel, holdNew = old.holdNew))
        save(sourceId, account)
    }

    private suspend fun usable(server: String, login: Login): Account = XtreamClient(http, server, login).account().also { problemOf(it)?.let { p -> throw SourceException(p) } }

    private fun problemOf(a: Account) = when (a.status) {
        AccountStatus.Expired -> Problem.Expired
        AccountStatus.Banned -> Problem.Banned
        AccountStatus.Disabled -> Problem.Disabled
        AccountStatus.Active -> null
    }

    private suspend fun save(id: Long, a: Account) = db.sources().account(id, a.status, a.expires, a.max, a.active, a.formats.joinToString(","))
    private suspend fun nextPlace() = db.sources().all().first().size
    private suspend fun source(id: Long) = db.sources().get(id) ?: throw SourceException(Problem.NotFound)

    /** Reads expiry and connections again. A problem is saved, so the card can show it. */
    suspend fun checkAccount(sourceId: Long) {
        val source = source(sourceId)
        if (source.kind != SourceKind.Xtream) return
        val account = client(source).account()
        save(sourceId, account)
        problemOf(account)?.let { db.sources().setProblem(sourceId, it.name); throw SourceException(it) }
    }

    /** Copies the playlist into the app, because the file may not be there next time. */
    suspend fun addFile(name: String, open: () -> InputStream): Long = withContext(Dispatchers.IO) {
        val copy = File(files!!.apply { mkdirs() }, "${java.util.UUID.randomUUID()}.m3u")
        try { open().use { from -> copy.outputStream().use { from.copyTo(it) } } } catch (e: java.io.IOException) { copy.delete(); throw SourceException(Problem.NotFound, e) }
        db.sources().add(SourceRow(kind = SourceKind.M3u, name = name, address = "", secret = seal("file:${copy.name}"), position = nextPlace()))
    }

    suspend fun addPlaylist(name: String, link: String, kind: SourceKind = SourceKind.M3u): Long {
        val address = parseAddress(link) ?: throw SourceException(Problem.Unreachable)
        return db.sources().add(SourceRow(kind = kind, name = name, address = address.server, secret = seal(link.trim()), position = nextPlace()))
    }

    /** Puts the categories in this order, all at once. */
    suspend fun orderCategories(sourceId: Long, type: ItemType, ids: List<String>) = db.write {
        val old = db.user().allChoices(sourceId).filter { it.type == type }.associateBy { it.categoryId }
        ids.forEachIndexed { i, id -> db.user().chooseCategory((old[id] ?: CategoryChoiceRow(sourceId, type, id)).copy(position = i)) }
    }

    /** A new name or link for a playlist. Without a link only the name changes. Favourites stay, and find their channels again. */
    suspend fun changePlaylist(sourceId: Long, name: String, link: String?) {
        val old = source(sourceId)
        if (link == null) return db.sources().rename(sourceId, name)
        val address = parseAddress(link) ?: throw SourceException(Problem.Unreachable)
        db.sources().update(SourceRow(old.id, old.kind, name, address.server, seal(link.trim()), old.position, old.lastRefresh, null, lastCategory = old.lastCategory, lastChannel = old.lastChannel, holdNew = old.holdNew))
    }

    suspend fun refresh(sourceId: Long, type: ItemType, onProgress: (Int) -> Unit = {}): ImportCount {
        val source = source(sourceId)
        try {
            val count = if (source.kind == SourceKind.Xtream) {
                importer.xtream(sourceId, type, client(source), onProgress)
            } else {
                val link = open(source).text("link")!!
                importer.m3u(sourceId, parseAddress(link)?.login, onProgress, source.kind == SourceKind.Free) { read ->
                    if (link.startsWith("file:")) withContext(Dispatchers.IO) { read(unzipped(File(files, link.drop(5)).inputStream())) } else http.get(link, read)
                }.getValue(type)
            }
            db.sources().refreshed(sourceId, System.currentTimeMillis())
            return count
        } catch (e: SourceException) {
            db.sources().setProblem(sourceId, e.problem.name)
            throw e
        }
    }

    suspend fun search(sourceId: Long, query: String, limit: Int = 60): List<ItemRow> {
        val words = cleanName(query).split(' ').filter { w -> w.isNotEmpty() && w.all { it.isLetterOrDigit() } }
        if (words.isEmpty()) return emptyList()
        // Names that start with the query come first, then shorter ones.
        val clean = words.joinToString(" ")
        val first = db.library().startingWith(sourceId, clean, clean + '\uFFFF', limit)
        if (first.size >= limit) return first
        val others = db.library().search(sourceId, words.joinToString(" ") { "$it*" }, limit * 3).sortedBy { it.cleanName.length }
        return (first + others).distinctBy { it.rowId }.take(limit)
    }

    suspend fun find(sourceId: Long, type: ItemType, saved: SavedKey): ItemRow? {
        var found: ItemRow? = null
        fun key(row: ItemRow?) = row?.let { found = it; SavedKey(it.providerId, it.cleanName) }
        val byId = db.library().byId(sourceId, type, saved.id)
        val byName = db.library().byName(sourceId, type, saved.cleanName)
        findSaved(saved, { key(byId) }, { key(byName) ?: null.also { found = byId } }) ?: return null
        return found
    }

    /** Built only when something plays, so links with logins are never stored. */
    suspend fun playable(sourceId: Long, item: ItemRow, lastFormat: String? = null): Playable {
        val source = source(sourceId)
        val secret = open(source)
        item.url?.let { return Playable(listOf(fillLogin(it, secret.text("link")?.let { l -> parseAddress(l)?.login })), item.userAgent, item.referrer) }
        val login = secret.login()!!
        val formats = if (item.type == ItemType.Live) liveFormats(source.formats.split(',').filter { it.isNotEmpty() }, lastFormat) else listOf(item.ext ?: "mp4")
        return Playable(formats.map { xtreamLink(source.address, login, item.type, item.providerId, it) }, null, null)
    }

    /** Asked for when a movie is featured or opened. A playlist has none. */
    suspend fun movie(sourceId: Long, item: ItemRow): Details? {
        val source = source(sourceId)
        return if (source.kind == SourceKind.Xtream) client(source).movie(item.providerId) else null
    }

    /** Asked for when a series opens. A playlist already has the episodes. */
    suspend fun series(sourceId: Long, series: ItemRow): Series {
        val source = source(sourceId)
        if (source.kind == SourceKind.Xtream) return client(source).series(series.providerId)
        val episodes = db.library().episodes(sourceId, ItemType.Series, series.providerId).map {
            Episode(it.seriesId, it.providerId, it.season, it.number, it.name, it.ext, it.url, it.plot, it.seconds)
        }
        return Series(Details(null, null, null, null, null, null), episodes)
    }

    suspend fun playable(sourceId: Long, episode: Episode): Playable {
        val source = source(sourceId)
        val secret = open(source)
        val link = episode.url?.let { fillLogin(it, secret.text("link")?.let { l -> parseAddress(l)?.login }) }
            ?: xtreamLink(source.address, secret.login()!!, ItemType.Series, episode.id, episode.ext ?: "mp4")
        return Playable(listOf(link), null, null)
    }

    private val guide = HashMap<Pair<Long, String>, Pair<Long, List<Programme>>>()

    /** What is already known about a channel, without asking. */
    fun knownNow(sourceId: Long, channelId: String): List<Programme>? = synchronized(guide) { guide[sourceId to channelId]?.takeIf { it.first > System.currentTimeMillis() / 1000 }?.second }

    /** What is on now and next. Kept until the current programme ends, or five minutes when there is no guide. */
    suspend fun nowAndNext(sourceId: Long, channelId: String): List<Programme> {
        val now = System.currentTimeMillis() / 1000
        synchronized(guide) { guide[sourceId to channelId]?.takeIf { it.first > now }?.let { return it.second } }
        val source = db.sources().get(sourceId)?.takeIf { it.kind == SourceKind.Xtream } ?: return emptyList()
        val list = try { client(source).nowAndNext(channelId).filter { it.end > now } } catch (_: SourceException) { emptyList() }
        synchronized(guide) { guide[sourceId to channelId] = (list.firstOrNull()?.end ?: (now + 300)) to list }
        return list
    }

    private fun client(source: SourceRow) = XtreamClient(http, source.address, open(source).login() ?: throw SourceException(Problem.WrongLogin))

    suspend fun remove(sourceId: Long) {
        val old = db.imports().ofSource(sourceId)
        val link = db.sources().get(sourceId)?.let(::link)
        db.write { db.sources().delete(sourceId); db.user().deleteAll(sourceId) }
        old.forEach { db.imports().clean(it) }
        if (link?.startsWith("file:") == true) File(files, link.drop(5)).delete()
    }

    // Lists

    fun list(sourceId: Long, type: ItemType, group: Group): ItemList = when (group) {
        Group.All -> object : ItemList {
            private val size = Once { db.library().count(sourceId, type) }
            override suspend fun count() = size.get()
            override suspend fun slice(offset: Int, limit: Int) = db.library().everything(sourceId, type, limit, offset)
            override suspend fun placeOf(item: ItemRow) = db.library().placeOf(sourceId, type, item.position)
        }
        is Group.Category -> object : ItemList {
            private val size = Once { db.library().countIn(sourceId, type, group.id) }
            override suspend fun count() = size.get()
            override suspend fun slice(offset: Int, limit: Int) = db.library().inCategory(sourceId, type, group.id, limit, offset)
            override suspend fun placeOf(item: ItemRow) = if (item.categoryId == group.id) db.library().placeIn(sourceId, type, group.id, item.position) else -1
        }
        Group.Favourites -> Loaded { favourites(sourceId, type) }
        Group.Recent -> Loaded { db.user().recent(sourceId, type).first().mapNotNull { find(sourceId, type, SavedKey(it.key.providerId, it.cleanName)) } }
        Group.New -> Loaded { db.library().newItems(sourceId, type) }
    }

    /** Short lists are read once, so a channel that is unfavourited while watching keeps its neighbours. */
    private class Loaded(read: suspend () -> List<ItemRow>) : ItemList {
        private val all = Once(read)
        override suspend fun count() = all.get().size
        override suspend fun slice(offset: Int, limit: Int) = all.get().drop(offset).take(limit)
        override suspend fun placeOf(item: ItemRow) = all.get().indexOfFirst { it.providerId == item.providerId }
    }

    private class Once<T : Any>(private val read: suspend () -> T) {
        private val lock = Mutex()
        private var value: T? = null
        suspend fun get(): T = lock.withLock { value ?: read().also { value = it } }
    }

    suspend fun favourites(sourceId: Long, type: ItemType): List<ItemRow> = db.user().favourites(sourceId).first().filter { it.key.type == type }
        .map { f -> find(sourceId, type, SavedKey(f.key.providerId, f.cleanName)) ?: missingItem(f.key, f.name, f.cleanName, f.logo) }

    suspend fun setFavourite(sourceId: Long, item: ItemRow, on: Boolean) {
        val mine = db.user().favourites(sourceId).first()
        // The same channel may have been saved under an older id.
        val saved = mine.filter { it.key.type == item.type && (it.key.providerId == item.providerId || (item.missing.not() && it.cleanName == item.cleanName)) }
        if (on && saved.isEmpty()) db.user().addFavourite(FavouriteRow(item.key(sourceId), item.name, item.cleanName, item.logo, mine.size, System.currentTimeMillis()))
        if (!on) saved.forEach { db.user().removeFavourite(sourceId, item.type, it.key.providerId) }
    }

    suspend fun hide(sourceId: Long, item: ItemRow) = db.user().hide(HiddenItemRow(item.key(sourceId), item.cleanName))

    suspend fun remember(sourceId: Long, item: ItemRow) = db.user().addRecent(RecentRow(item.key(sourceId), item.cleanName, System.currentTimeMillis()))

    /** A title counts as watched once only its credits are left. */
    suspend fun saveProgress(sourceId: Long, item: ItemRow, episodeId: String, seconds: Int, length: Int) {
        if (length <= 0) return
        db.user().saveProgress(ProgressRow(item.key(sourceId), episodeId, item.cleanName, seconds, length, seconds >= length * 0.95, System.currentTimeMillis()))
    }

    suspend fun setWatched(sourceId: Long, item: ItemRow, episodeId: String, watched: Boolean) =
        db.user().saveProgress(ProgressRow(item.key(sourceId), episodeId, item.cleanName, 0, 1, watched, System.currentTimeMillis()))

    /** Up to [limit] titles that were started and not finished, newest first. A series appears once. */
    suspend fun continueWatching(sourceId: Long, limit: Int = 12): List<Started> = db.user().continueWatching(sourceId).first()
        .filter { it.seconds > 0 }.distinctBy { it.key }.take(limit)
        .mapNotNull { p -> find(sourceId, p.key.type, SavedKey(p.key.providerId, p.cleanName))?.let { Started(it, p) } }

    // Secrets. Never logged, shown or sent anywhere but to the source itself.

    internal fun seal(login: Login) = secrets.seal(buildJsonObject { put("username", login.username); put("password", login.password) }.toString())
    internal fun seal(link: String) = secrets.seal(buildJsonObject { put("link", link) }.toString())
    fun login(source: SourceRow): Login? = try { open(source).login() } catch (_: SourceException) { null }
    fun link(source: SourceRow): String? = try { open(source).text("link") } catch (_: SourceException) { null }

    private fun open(source: SourceRow): JsonObject =
        source.secret?.let(secrets::open)?.let { Json.parseToJsonElement(it) as JsonObject } ?: throw SourceException(Problem.WrongLogin)

    private fun JsonObject.login(): Login? = Login((this["username"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return null, (this["password"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return null)
}
