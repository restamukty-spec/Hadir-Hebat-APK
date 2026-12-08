package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceCacheDao {
    @Query("SELECT * FROM cached_attendance ORDER BY dateKey DESC, checkInTimeWib DESC")
    fun observeAll(): Flow<List<CachedAttendanceEntity>>

    @Query("SELECT * FROM cached_attendance WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CachedAttendanceEntity?

    @Query("SELECT * FROM cached_attendance WHERE pendingSync = 1 ORDER BY updatedAtMillis ASC")
    suspend fun getPendingSync(): List<CachedAttendanceEntity>

    @Query("SELECT COUNT(*) FROM cached_attendance WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT id FROM cached_attendance WHERE pendingSync = 1")
    suspend fun getPendingIds(): List<String>

    @Query("SELECT * FROM cached_attendance WHERE pendingSync = 0")
    suspend fun getSyncedSnapshots(): List<CachedAttendanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedAttendanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CachedAttendanceEntity>)

    @Query("UPDATE cached_attendance SET pendingSync = 0 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("DELETE FROM cached_attendance WHERE id = :id AND pendingSync = 0")
    suspend fun deleteSyncedById(id: String)
}

@Dao
interface G7KaihCacheDao {
    @Query("SELECT * FROM cached_g7kaih ORDER BY dateKey DESC, completedCount DESC")
    fun observeAll(): Flow<List<CachedG7KaihEntity>>

    @Query("SELECT * FROM cached_g7kaih WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CachedG7KaihEntity?

    @Query("SELECT * FROM cached_g7kaih WHERE pendingSync = 1 ORDER BY updatedAtMillis ASC")
    suspend fun getPendingSync(): List<CachedG7KaihEntity>

    @Query("SELECT COUNT(*) FROM cached_g7kaih WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT id FROM cached_g7kaih WHERE pendingSync = 1")
    suspend fun getPendingIds(): List<String>

    @Query("SELECT * FROM cached_g7kaih WHERE pendingSync = 0")
    suspend fun getSyncedSnapshots(): List<CachedG7KaihEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedG7KaihEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CachedG7KaihEntity>)

    @Query("UPDATE cached_g7kaih SET pendingSync = 0 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("DELETE FROM cached_g7kaih WHERE id = :id AND pendingSync = 0")
    suspend fun deleteSyncedById(id: String)
}

@Dao
interface SessionCacheDao {
    @Query("SELECT * FROM cached_school_config WHERE id = 'main' LIMIT 1")
    fun observeSchoolConfig(): Flow<CachedSchoolConfigEntity?>

    @Query("SELECT * FROM cached_school_config WHERE id = 'main' LIMIT 1")
    suspend fun getSchoolConfig(): CachedSchoolConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchoolConfig(entity: CachedSchoolConfigEntity)

    @Query("SELECT * FROM cached_my_profile WHERE email = :email LIMIT 1")
    fun observeProfile(email: String): Flow<CachedProfileEntity?>

    @Query("SELECT * FROM cached_my_profile WHERE email = :email LIMIT 1")
    suspend fun getProfile(email: String): CachedProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(entity: CachedProfileEntity)

    @Query("SELECT * FROM cached_login_accounts ORDER BY className ASC, fullName ASC")
    fun observeLoginAccounts(): Flow<List<CachedLoginAccountEntity>>

    @Query("SELECT * FROM cached_login_accounts")
    suspend fun getAllLoginAccounts(): List<CachedLoginAccountEntity>

    @Query("SELECT * FROM cached_login_accounts WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    suspend fun getLoginAccountByUsername(username: String): CachedLoginAccountEntity?

    @Query("SELECT * FROM cached_login_accounts WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    fun observeLoginAccountByEmail(email: String): Flow<CachedLoginAccountEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoginAccounts(entities: List<CachedLoginAccountEntity>)

    @Query("DELETE FROM cached_login_accounts WHERE id = :id")
    suspend fun deleteLoginAccountById(id: String)
}
