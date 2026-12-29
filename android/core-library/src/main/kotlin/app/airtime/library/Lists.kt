package app.airtime.library

import androidx.paging.PagingSource
import androidx.paging.PagingState
import app.airtime.database.ItemKey
import app.airtime.database.ItemRow

/** A list on the left of Live, Movies and Series: the fixed ones first, then the source's own categories. */
sealed interface Group {
    data object All : Group
    data object Favourites : Group
    data object Recent : Group
    data object New : Group
    data class Category(val id: String) : Group

    fun save() = when (this) { All -> "*all"; Favourites -> "*favourites"; Recent -> "*recent"; New -> "*new"; is Category -> "=$id" }

    companion object {
        fun read(text: String?): Group? = when (text) {
            null -> null
            "*all" -> All
            "*favourites" -> Favourites
            "*recent" -> Recent
            "*new" -> New
            else -> if (text.startsWith("=")) Category(text.drop(1)) else null
        }
    }
}

/** Any list of channels, movies or series. Channel up and down walk the same list that is on screen. */
interface ItemList {
    suspend fun count(): Int
    suspend fun slice(offset: Int, limit: Int): List<ItemRow>
    /** Where an item stands, or -1. */
    suspend fun placeOf(item: ItemRow): Int
    suspend fun at(index: Int): ItemRow? = slice(index, 1).firstOrNull()
}

class FixedList(val items: List<ItemRow>) : ItemList {
    override suspend fun count() = items.size
    override suspend fun slice(offset: Int, limit: Int) = items.drop(offset).take(limit)
    override suspend fun placeOf(item: ItemRow) = items.indexOfFirst { it.providerId == item.providerId }
}

/** A favourite that is no longer in the source's list. It stays, greyed out. */
val ItemRow.missing get() = libraryId < 0

fun ItemRow.key(sourceId: Long) = ItemKey(sourceId, type, providerId)

internal fun missingItem(key: ItemKey, name: String, cleanName: String, logo: String?) = ItemRow(
    rowId = -1, libraryId = -1, position = 0, type = key.type, providerId = key.providerId, name = name, cleanName = cleanName, categoryId = "",
    number = null, logo = logo, epgId = null, ext = null, url = null, userAgent = null, referrer = null, added = null, rating = null, adult = false,
)

/** Loads only the part of a list that is on screen. Its size is known at once, so the scroll position can be restored. */
class ItemPages(private val list: ItemList) : PagingSource<Int, ItemRow>() {
    override val jumpingSupported get() = true
    override fun getRefreshKey(state: PagingState<Int, ItemRow>) = state.anchorPosition?.let { maxOf(0, it - state.config.initialLoadSize / 2) }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, ItemRow> {
        val total = list.count()
        val key = (params.key ?: 0).coerceIn(0, total)
        val start = if (params is LoadParams.Prepend) maxOf(0, key - params.loadSize) else key
        val rows = list.slice(start, if (params is LoadParams.Prepend) key - start else params.loadSize)
        val end = start + rows.size
        return LoadResult.Page(rows, start.takeIf { it > 0 }, end.takeIf { it < total && rows.isNotEmpty() }, start, maxOf(0, total - end))
    }
}
