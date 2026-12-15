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

@Entity(tableName = "cached_families")
data class CachedFamilyEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val familyName: String,
    val treeTitle: String,
    val treeType: String,
    val oldestAncestorName: String?,
    val memberCount: Int,
    val lastSyncedMillis: Long
)

@Entity(tableName = "cached_members")
data class CachedMemberEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val fullName: String,
    val gender: String,
    val birthYear: Long?,
    val birthPlace: String?,
    val branchName: String?,
    val deceased: Boolean,
    val generationHint: Long
)

@Entity(tableName = "pending_sync_ops")
data class PendingSyncOpEntity(
    @PrimaryKey(autoGenerate = true) val opId: Long = 0,
    val familyId: String,
    val opType: String,
    val summary: String,
    val createdAtMillis: Long
)

@Dao
interface JuthooriCacheDao {
    @Query("SELECT * FROM cached_families ORDER BY lastSyncedMillis DESC")
    fun observeCachedFamilies(): Flow<List<CachedFamilyEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFamilies(items: List<CachedFamilyEntity>)

    @Query("SELECT * FROM cached_members WHERE familyId = :familyId")
    fun observeCachedMembers(familyId: String): Flow<List<CachedMemberEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(items: List<CachedMemberEntity>)

    @Query("DELETE FROM cached_members WHERE familyId = :familyId")
    suspend fun clearMembersForFamily(familyId: String)

    @Query("SELECT * FROM pending_sync_ops ORDER BY createdAtMillis DESC")
    fun observePendingOps(): Flow<List<PendingSyncOpEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingOp(op: PendingSyncOpEntity)

    @Query("DELETE FROM pending_sync_ops")
    suspend fun clearPendingOps()
}

@Database(
    entities = [CachedFamilyEntity::class, CachedMemberEntity::class, PendingSyncOpEntity::class],
    version = 1,
    exportSchema = false
)
abstract class JuthooriDatabase : RoomDatabase() {
    abstract fun cacheDao(): JuthooriCacheDao

    companion object {
        @Volatile
        private var INSTANCE: JuthooriDatabase? = null

        fun getInstance(context: Context): JuthooriDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JuthooriDatabase::class.java,
                    "juthoori_offline_cache.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
