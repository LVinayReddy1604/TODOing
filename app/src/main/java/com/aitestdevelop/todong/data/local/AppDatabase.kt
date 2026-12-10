package com.aitestdevelop.todong.data.local

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalTime

class Converters {
    @TypeConverter fun dateToLong(d: LocalDate?): Long? = d?.toEpochDay()
    @TypeConverter fun longToDate(v: Long?): LocalDate? = v?.let(LocalDate::ofEpochDay)
    @TypeConverter fun timeToInt(t: LocalTime?): Int? = t?.toSecondOfDay()
    @TypeConverter fun intToTime(v: Int?): LocalTime? = v?.let { LocalTime.ofSecondOfDay(it.toLong()) }
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE deleted = 0")
    fun observeActive(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE deleted = 0")
    suspend fun active(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun byId(id: String): TaskEntity?

    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Query("SELECT * FROM tasks WHERE dirty = 1")
    suspend fun dirty(): List<TaskEntity>

    @Query("UPDATE tasks SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markClean(id: String, updatedAt: Long)
}

@Dao
interface ItemStateDao {
    /** States that matter for [date]: the day's own states and items postponed *to* that day. */
    @Query("SELECT * FROM item_states WHERE date = :date OR postponedTo = :date")
    fun observeFor(date: LocalDate): Flow<List<ItemStateEntity>>

    @Query("SELECT * FROM item_states WHERE date = :date OR postponedTo = :date")
    suspend fun statesFor(date: LocalDate): List<ItemStateEntity>

    @Query("SELECT * FROM item_states WHERE itemKey = :key AND date = :date")
    suspend fun get(key: String, date: LocalDate): ItemStateEntity?

    @Query("SELECT * FROM item_states WHERE date BETWEEN :from AND :to")
    suspend fun between(from: LocalDate, to: LocalDate): List<ItemStateEntity>

    @Query("SELECT DISTINCT date FROM item_states WHERE status = 'DONE' OR postponedDone = 1 ORDER BY date")
    suspend fun doneDates(): List<LocalDate>

    @Query("SELECT MIN(date) FROM item_states")
    suspend fun earliestDate(): LocalDate?

    @Upsert
    suspend fun upsert(state: ItemStateEntity)

    @Query("SELECT * FROM item_states WHERE dirty = 1")
    suspend fun dirty(): List<ItemStateEntity>

    @Query("UPDATE item_states SET dirty = 0 WHERE itemKey = :key AND date = :date AND updatedAt = :updatedAt")
    suspend fun markClean(key: String, date: LocalDate, updatedAt: Long)
}

@Dao
interface GoogleTaskDao {
    @Query("SELECT * FROM google_tasks WHERE due = :date")
    fun observeOn(date: LocalDate): Flow<List<GoogleTaskEntity>>

    @Query("SELECT * FROM google_tasks WHERE due = :date")
    suspend fun on(date: LocalDate): List<GoogleTaskEntity>

    @Query("SELECT * FROM google_tasks WHERE due BETWEEN :from AND :to")
    suspend fun between(from: LocalDate, to: LocalDate): List<GoogleTaskEntity>

    @Query("SELECT * FROM google_tasks WHERE id = :id")
    suspend fun byId(id: String): GoogleTaskEntity?

    @Query("SELECT * FROM google_tasks WHERE dirty = 1")
    suspend fun dirty(): List<GoogleTaskEntity>

    @Upsert
    suspend fun upsert(task: GoogleTaskEntity)

    @Upsert
    suspend fun upsertAll(tasks: List<GoogleTaskEntity>)

    /** Remove tasks deleted on Google's side (not seen in the latest pull window). */
    @Query("DELETE FROM google_tasks WHERE syncGen != :gen AND dirty = 0 AND due BETWEEN :from AND :to")
    suspend fun deleteStale(gen: Long, from: LocalDate, to: LocalDate)

    /** Mark existing repeating occurrences as seen, so a failed MCP fetch doesn't delete them. */
    @Query("UPDATE google_tasks SET syncGen = :gen WHERE id LIKE 'mcp:%'")
    suspend fun keepRecurring(gen: Long)

    @Query("DELETE FROM google_tasks")
    suspend fun clear()
}

@Dao
interface ItemOrderDao {
    @Query("SELECT * FROM item_order WHERE date = :date")
    fun observeFor(date: LocalDate): Flow<List<ItemOrderEntity>>

    @Query("SELECT * FROM item_order WHERE date = :date")
    suspend fun forDate(date: LocalDate): List<ItemOrderEntity>

    @Query("DELETE FROM item_order WHERE date = :date")
    suspend fun clear(date: LocalDate)

    @Upsert
    suspend fun upsertAll(rows: List<ItemOrderEntity>)

    @androidx.room.Transaction
    suspend fun replace(date: LocalDate, uids: List<String>) {
        clear(date)
        upsertAll(uids.mapIndexed { i, u -> ItemOrderEntity(date, u, i) })
    }
}

@Database(
    entities = [TaskEntity::class, ItemStateEntity::class, GoogleTaskEntity::class, ItemOrderEntity::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao
    abstract fun states(): ItemStateDao
    abstract fun googleTasks(): GoogleTaskDao
    abstract fun order(): ItemOrderDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "todong.db").build()
    }
}
