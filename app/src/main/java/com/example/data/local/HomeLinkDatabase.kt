package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "offline_locations")
data class OfflineLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val householdId: String,
    val userId: String,
    val displayName: String,
    val deviceName: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val source: String,
    val batteryLevel: Int,
    val recordedAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val messageId: String,
    val householdId: String,
    val senderName: String,
    val channel: String,
    val msgType: String,
    val body: String,
    val createdAtEpochMs: Long
)

@Dao
interface OfflineLocationDao {
    @Query("SELECT * FROM offline_locations WHERE householdId = :householdId ORDER BY recordedAtEpochMs DESC LIMIT 50")
    fun observeLocations(householdId: String): Flow<List<OfflineLocationEntity>>

    @Query("SELECT * FROM offline_locations WHERE householdId = :householdId AND synced = 0 ORDER BY recordedAtEpochMs ASC")
    suspend fun getPending(householdId: String): List<OfflineLocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: OfflineLocationEntity): Long

    @Query("UPDATE offline_locations SET synced = 1 WHERE id = :id")
    suspend fun markSynced(id: Long)

    @Query("DELETE FROM offline_locations WHERE recordedAtEpochMs < :cutoffEpochMs")
    suspend fun purgeOlderThan(cutoffEpochMs: Long)
}

@Dao
interface CachedMessageDao {
    @Query("SELECT * FROM cached_messages WHERE householdId = :householdId ORDER BY createdAtEpochMs DESC LIMIT 200")
    fun observeCached(householdId: String): Flow<List<CachedMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedMessageEntity>)

    @Query("DELETE FROM cached_messages WHERE householdId = :householdId")
    suspend fun clearHousehold(householdId: String)
}

@Database(
    entities = [OfflineLocationEntity::class, CachedMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class HomeLinkDatabase : RoomDatabase() {
    abstract fun offlineLocationDao(): OfflineLocationDao
    abstract fun cachedMessageDao(): CachedMessageDao

    companion object {
        @Volatile
        private var INSTANCE: HomeLinkDatabase? = null

        fun getInstance(context: Context): HomeLinkDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HomeLinkDatabase::class.java,
                    "homelink_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
