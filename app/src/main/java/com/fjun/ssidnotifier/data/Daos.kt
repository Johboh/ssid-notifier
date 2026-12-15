package com.fjun.ssidnotifier.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM rule ORDER BY ssid COLLATE NOCASE, name COLLATE NOCASE")
    fun observeAll(): Flow<List<Rule>>

    @Query("SELECT * FROM rule WHERE id = :id")
    suspend fun get(id: Long): Rule?

    /** SSIDs are case sensitive, and so is this comparison. */
    @Query("SELECT * FROM rule WHERE enabled = 1 AND ssid = :ssid")
    suspend fun enabledForSsid(ssid: String): List<Rule>

    @Query("SELECT COUNT(*) FROM rule WHERE enabled = 1")
    suspend fun countEnabled(): Int

    @Insert
    suspend fun insert(rule: Rule): Long

    @Update
    suspend fun update(rule: Rule)

    @Query("UPDATE rule SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Delete
    suspend fun delete(rule: Rule)
}

@Dao
interface ConnectionDao {
    @Query("SELECT * FROM connection WHERE networkKey = :networkKey")
    suspend fun findByKey(networkKey: String): Connection?

    @Insert
    suspend fun insert(connection: Connection): Long

    @Query("SELECT * FROM connection ORDER BY detectedAt DESC LIMIT 1")
    fun observeLatest(): Flow<Connection?>

    @Query("DELETE FROM connection WHERE detectedAt < :before")
    suspend fun deleteOlderThan(before: Long)
}

@Dao
interface DeliveryDao {
    @Insert
    suspend fun insert(delivery: Delivery): Long

    @Update
    suspend fun update(delivery: Delivery)

    @Query("SELECT * FROM delivery WHERE id = :id")
    suspend fun get(id: Long): Delivery?

    @Query("SELECT * FROM delivery WHERE status = 'PENDING' AND nextAttemptAt <= :now ORDER BY createdAt")
    suspend fun due(now: Long): List<Delivery>

    @Query("SELECT MIN(nextAttemptAt) FROM delivery WHERE status = 'PENDING'")
    suspend fun nextAttemptAt(): Long?

    @Query(
        "UPDATE delivery SET status = 'SUPERSEDED', finishedAt = :now " +
            "WHERE ruleId = :ruleId AND status = 'PENDING' AND id != :keepId",
    )
    suspend fun supersedePending(ruleId: Long, keepId: Long, now: Long): Int

    @Insert
    suspend fun insertAttempt(attempt: Attempt)

    @Transaction
    @Query("SELECT * FROM delivery ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<DeliveryWithAttempts>>

    @Query("SELECT * FROM delivery ORDER BY createdAt DESC LIMIT 1")
    fun observeLatest(): Flow<Delivery?>

    @Query("SELECT COUNT(*) FROM delivery WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM delivery WHERE status = 'FAILED' AND createdAt >= :since")
    fun observeFailedCount(since: Long): Flow<Int>

    @Query("DELETE FROM delivery WHERE status != 'PENDING' AND createdAt < :before")
    suspend fun deleteFinishedOlderThan(before: Long)
}

@Dao
interface LogDao {
    @Insert
    suspend fun insert(event: LogEvent)

    @Query("SELECT * FROM log_event WHERE level IN (:levels) ORDER BY time DESC, id DESC LIMIT :limit")
    fun observe(levels: List<LogLevel>, limit: Int): Flow<List<LogEvent>>

    @Query("DELETE FROM log_event WHERE time < :before")
    suspend fun deleteOlderThan(before: Long)
}
