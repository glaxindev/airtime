package app.airtime.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import app.airtime.model.AccountStatus
import app.airtime.model.Category
import app.airtime.model.Episode
import app.airtime.model.Item
import app.airtime.model.ItemType
import app.airtime.model.SourceKind

/** [secret] holds the login or playlist link, encrypted with a key from the Android Keystore. */
@Entity(tableName = "source")
class SourceRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: SourceKind,
    val name: String,
    /** Server only, never a login. Shown on the card. */
    val address: String,
    val secret: ByteArray?,
    val position: Int = 0,
    val lastRefresh: Long? = null,
    val problem: String? = null,
    val status: AccountStatus? = null,
    val expires: Long? = null,
    val maxConnections: Int? = null,
    val activeConnections: Int? = null,
    /** Comma separated, such as "ts,m3u8". */
    val formats: String = "",
    val lastCategory: String? = null,
    val lastChannel: String? = null,
    /** New channels wait in the New tray after a refresh, until the user adds them. */
    val holdNew: Boolean = false,
)

/**
 * One import of one kind of item. A refresh fills a new library while the old one stays in use, then they swap in one step.
 */
@Entity(tableName = "library", indices = [Index("sourceId", "type")])
data class LibraryRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: Long,
    val type: ItemType,
    val ready: Boolean = false,
    val items: Int = 0,
    val skipped: Int = 0,
    val finished: Long? = null,
)

@Entity(tableName = "category", primaryKeys = ["libraryId", "id"])
data class CategoryRow(val libraryId: Long, val id: String, val name: String, val position: Int, val adult: Boolean, val items: Int = 0) {
    constructor(libraryId: Long, c: Category, position: Int) : this(libraryId, c.id, c.name, position, c.adult)
}

@Entity(
    tableName = "item",
    indices = [Index("libraryId", "categoryId", "position"), Index("libraryId", "position"), Index("libraryId", "providerId"), Index("libraryId", "cleanName"), Index("libraryId", "added")],
)
data class ItemRow(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "rowid") val rowId: Long = 0,
    val libraryId: Long,
    val position: Int,
    val type: ItemType,
    val providerId: String,
    val name: String,
    val cleanName: String,
    val categoryId: String,
    val number: Int?,
    val logo: String?,
    val epgId: String?,
    val ext: String?,
    val url: String?,
    val userAgent: String?,
    val referrer: String?,
    val added: Long?,
    val rating: Double?,
    val adult: Boolean,
) {
    constructor(libraryId: Long, position: Int, i: Item, cleanName: String) : this(
        0, libraryId, position, i.type, i.id, i.name, cleanName, i.categoryId, i.number, i.logo, i.epgId, i.ext, i.url, i.userAgent, i.referrer, i.added, i.rating, i.adult,
    )
}

@Fts4(contentEntity = ItemRow::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "item_search")
data class ItemSearch(val cleanName: String)

@Entity(tableName = "episode", primaryKeys = ["libraryId", "seriesId", "season", "number", "providerId"])
data class EpisodeRow(
    val libraryId: Long, val seriesId: String, val season: Int, val number: Int, val providerId: String, val name: String,
    val ext: String?, val url: String?, val plot: String?, val seconds: Int?,
) {
    constructor(libraryId: Long, e: Episode) : this(libraryId, e.seriesId, e.season, e.number, e.id, e.name, e.ext, e.url, e.plot, e.seconds)
}

/** Everything the user made is keyed by the provider's id, with the clean name as a second way to find it. */
data class ItemKey(val sourceId: Long, val type: ItemType, val providerId: String)

@Entity(tableName = "favourite", primaryKeys = ["sourceId", "type", "providerId"])
data class FavouriteRow(@Embedded val key: ItemKey, val name: String, val cleanName: String, val logo: String?, val position: Int, val added: Long)

/** For an episode, providerId is the series and episodeId the episode. */
@Entity(tableName = "progress", primaryKeys = ["sourceId", "type", "providerId", "episodeId"])
data class ProgressRow(@Embedded val key: ItemKey, val episodeId: String = "", val cleanName: String, val seconds: Int, val length: Int, val watched: Boolean, val updated: Long)

@Entity(tableName = "recent", primaryKeys = ["sourceId", "type", "providerId"])
data class RecentRow(@Embedded val key: ItemKey, val cleanName: String, val watched: Long)

@Entity(tableName = "hidden_item", primaryKeys = ["sourceId", "type", "providerId"])
data class HiddenItemRow(@Embedded val key: ItemKey, val cleanName: String)

@Entity(tableName = "new_item", primaryKeys = ["sourceId", "type", "providerId"])
data class NewItemRow(@Embedded val key: ItemKey)

/** [hidden] null means the default: adult categories start hidden. */
@Entity(tableName = "category_choice", primaryKeys = ["sourceId", "type", "categoryId"])
data class CategoryChoiceRow(val sourceId: Long, val type: ItemType, val categoryId: String, val hidden: Boolean? = null, val pinned: Boolean = false, val position: Int? = null)
