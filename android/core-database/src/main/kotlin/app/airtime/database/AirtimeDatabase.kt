package app.airtime.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import app.airtime.model.ItemType
import kotlinx.coroutines.flow.Flow

/** The library in use, or during the very first import the one being filled, so channels show at once. */
private const val CURRENT = "(SELECT id FROM library WHERE sourceId = :sourceId AND type = :type ORDER BY ready DESC, id DESC LIMIT 1)"

/** Libraries in use for a source, and nothing the user hid. */
private const val VISIBLE = "item.libraryId IN (SELECT MAX(id) FROM library WHERE sourceId = :sourceId AND ready = (SELECT MAX(ready) FROM library l WHERE l.sourceId = :sourceId AND l.type = library.type) GROUP BY type) " +
    "AND item.adult = 0 AND NOT EXISTS (SELECT 1 FROM category c LEFT JOIN category_choice u ON u.sourceId = :sourceId AND u.type = item.type AND u.categoryId = c.id " +
    "WHERE c.libraryId = item.libraryId AND c.id = item.categoryId AND COALESCE(u.hidden, c.adult) = 1)"

@Dao
interface SourceDao {
    @Query("SELECT * FROM source ORDER BY position, id") fun all(): Flow<List<SourceRow>>
    @Query("SELECT * FROM source WHERE id = :id") suspend fun get(id: Long): SourceRow?
    @Insert suspend fun add(source: SourceRow): Long
    @Update suspend fun update(source: SourceRow)
    @Query("UPDATE source SET problem = :problem WHERE id = :id") suspend fun setProblem(id: Long, problem: String?)
    @Query("UPDATE source SET lastRefresh = :time, problem = NULL WHERE id = :id") suspend fun refreshed(id: Long, time: Long)
    @Query("UPDATE source SET lastCategory = :category, lastChannel = :channel WHERE id = :id") suspend fun remember(id: Long, category: String?, channel: String?)
    @Query("DELETE FROM source WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface ImportDao {
    @Insert suspend fun start(library: LibraryRow): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addCategories(rows: List<CategoryRow>)
    @Insert suspend fun addItems(rows: List<ItemRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addEpisodes(rows: List<EpisodeRow>)
    @Query("UPDATE library SET ready = 1, items = :items, skipped = :skipped, finished = :time WHERE id = :id") suspend fun markReady(id: Long, items: Int, skipped: Int, time: Long)
    @Query("UPDATE category SET items = (SELECT COUNT(*) FROM item WHERE libraryId = :id AND categoryId = category.id) WHERE libraryId = :id") suspend fun countCategories(id: Long)
    @Query("SELECT id FROM library WHERE sourceId = :sourceId AND type = :type AND id != :keep") suspend fun others(sourceId: Long, type: ItemType, keep: Long): List<Long>
    @Query("SELECT id FROM library WHERE ready = 0") suspend fun unfinished(): List<Long>
    @Query("SELECT id FROM library WHERE sourceId = :sourceId") suspend fun ofSource(sourceId: Long): List<Long>
    @Query("DELETE FROM library WHERE id = :id") suspend fun deleteLibrary(id: Long)
    @Query("DELETE FROM category WHERE libraryId = :id") suspend fun deleteCategories(id: Long)
    @Query("DELETE FROM episode WHERE libraryId = :id") suspend fun deleteEpisodes(id: Long)
    @Query("DELETE FROM item WHERE rowid IN (SELECT rowid FROM item WHERE libraryId = :id LIMIT 2000)") suspend fun deleteSomeItems(id: Long): Int

    /** The swap. Readers see either the old library or the new one, never a mix. Returns the libraries to clean up. */
    @Transaction
    suspend fun finish(library: LibraryRow, items: Int, skipped: Int, time: Long): List<Long> {
        countCategories(library.id)
        markReady(library.id, items, skipped, time)
        val old = others(library.sourceId, library.type, library.id)
        old.forEach { deleteLibrary(it) }
        return old
    }

    /** Small steps, so reading and writing continue in between. */
    suspend fun clean(id: Long) {
        deleteLibrary(id)
        deleteCategories(id)
        deleteEpisodes(id)
        while (deleteSomeItems(id) > 0) Unit
    }
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library WHERE sourceId = :sourceId AND type = :type ORDER BY ready DESC, id DESC LIMIT 1")
    fun current(sourceId: Long, type: ItemType): Flow<LibraryRow?>

    @Query(
        "SELECT c.* FROM category c LEFT JOIN category_choice u ON u.sourceId = :sourceId AND u.type = :type AND u.categoryId = c.id " +
            "WHERE c.libraryId = $CURRENT AND COALESCE(u.hidden, c.adult) = 0 ORDER BY COALESCE(u.pinned, 0) DESC, COALESCE(u.position, c.position)",
    )
    fun categories(sourceId: Long, type: ItemType): Flow<List<CategoryRow>>

    @Query("SELECT * FROM item WHERE libraryId = $CURRENT AND categoryId = :categoryId ORDER BY position LIMIT :limit OFFSET :offset")
    suspend fun inCategory(sourceId: Long, type: ItemType, categoryId: String, limit: Int, offset: Int): List<ItemRow>

    @Query("SELECT * FROM item WHERE libraryId = $CURRENT AND providerId = :providerId ORDER BY position LIMIT 1")
    suspend fun byId(sourceId: Long, type: ItemType, providerId: String): ItemRow?

    @Query("SELECT * FROM item WHERE libraryId = $CURRENT AND cleanName = :cleanName ORDER BY position LIMIT 1")
    suspend fun byName(sourceId: Long, type: ItemType, cleanName: String): ItemRow?

    @Query("SELECT * FROM episode WHERE libraryId = $CURRENT AND seriesId = :seriesId ORDER BY season, number")
    suspend fun episodes(sourceId: Long, type: ItemType, seriesId: String): List<EpisodeRow>

    @Query(
        "SELECT item.* FROM item_search JOIN item ON item.rowid = item_search.rowid WHERE item_search MATCH :words AND $VISIBLE LIMIT :limit",
    )
    suspend fun search(sourceId: Long, words: String, limit: Int): List<ItemRow>

    /** Names that begin with the text, from the index. */
    @Query("SELECT item.* FROM item WHERE item.cleanName >= :start AND item.cleanName < :end AND $VISIBLE ORDER BY item.cleanName LIMIT :limit")
    suspend fun startingWith(sourceId: Long, start: String, end: String, limit: Int): List<ItemRow>
}

@Dao
interface UserDao {
    @Query("SELECT * FROM favourite WHERE sourceId = :sourceId ORDER BY position, added") fun favourites(sourceId: Long): Flow<List<FavouriteRow>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addFavourite(row: FavouriteRow)
    @Query("DELETE FROM favourite WHERE sourceId = :sourceId AND type = :type AND providerId = :providerId") suspend fun removeFavourite(sourceId: Long, type: ItemType, providerId: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveProgress(row: ProgressRow)
    @Query("SELECT * FROM progress WHERE sourceId = :sourceId AND watched = 0 ORDER BY updated DESC LIMIT 20") fun continueWatching(sourceId: Long): Flow<List<ProgressRow>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addRecent(row: RecentRow)
    @Query("SELECT * FROM recent WHERE sourceId = :sourceId AND type = :type ORDER BY watched DESC LIMIT 30") fun recent(sourceId: Long, type: ItemType): Flow<List<RecentRow>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun hide(row: HiddenItemRow)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun chooseCategory(row: CategoryChoiceRow)
    @Query("DELETE FROM favourite WHERE sourceId = :sourceId") suspend fun deleteFavourites(sourceId: Long)
    @Query("DELETE FROM progress WHERE sourceId = :sourceId") suspend fun deleteProgress(sourceId: Long)
    @Query("DELETE FROM recent WHERE sourceId = :sourceId") suspend fun deleteRecent(sourceId: Long)
    @Query("DELETE FROM hidden_item WHERE sourceId = :sourceId") suspend fun deleteHidden(sourceId: Long)
    @Query("DELETE FROM category_choice WHERE sourceId = :sourceId") suspend fun deleteChoices(sourceId: Long)

    @Transaction
    suspend fun deleteAll(sourceId: Long) {
        deleteFavourites(sourceId); deleteProgress(sourceId); deleteRecent(sourceId); deleteHidden(sourceId); deleteChoices(sourceId)
    }
}

@Database(
    entities = [
        SourceRow::class, LibraryRow::class, CategoryRow::class, ItemRow::class, ItemSearch::class, EpisodeRow::class,
        FavouriteRow::class, ProgressRow::class, RecentRow::class, HiddenItemRow::class, CategoryChoiceRow::class,
    ],
    version = 1,
)
abstract class AirtimeDatabase : RoomDatabase() {
    abstract fun sources(): SourceDao
    abstract fun imports(): ImportDao
    abstract fun library(): LibraryDao
    abstract fun user(): UserDao

    companion object {
        fun open(context: Context, name: String? = "airtime.db"): AirtimeDatabase =
            (if (name == null) Room.inMemoryDatabaseBuilder(context, AirtimeDatabase::class.java) else Room.databaseBuilder(context, AirtimeDatabase::class.java, name))
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
