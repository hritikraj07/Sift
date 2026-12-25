package com.sift.gallery.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class MonthStatRow(
    val yearMonth: String,
    val reviewedCount: Int,
    val keptCount: Int,
    val markedDeleteCount: Int,
    val bytesMarkedDelete: Long
)

@Dao
interface SiftDao {
    @Query("SELECT * FROM media_decisions WHERE decision = 'DELETE' AND isConfirmedDeleted = 0 ORDER BY decidedAtMs DESC")
    fun observePendingDeletions(): Flow<List<MediaDecisionEntity>>

    @Query("SELECT * FROM media_decisions WHERE decision = 'DELETE' AND isConfirmedDeleted = 0")
    suspend fun getPendingDeletionsOnce(): List<MediaDecisionEntity>

    @Query("SELECT mediaId FROM media_decisions WHERE decision = 'KEEP' AND isConfirmedDeleted = 0")
    fun observeKeptMediaIds(): Flow<List<Long>>

    @Query("SELECT mediaId FROM media_decisions WHERE isConfirmedDeleted = 0")
    fun observeDecidedMediaIds(): Flow<List<Long>>

    @Query("SELECT * FROM media_decisions WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getDecisionByMediaId(mediaId: Long): MediaDecisionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDecision(entity: MediaDecisionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDecisions(entities: List<MediaDecisionEntity>)

    @Query("DELETE FROM media_decisions WHERE mediaId = :mediaId")
    suspend fun deleteDecisionByMediaId(mediaId: Long)

    @Query("DELETE FROM media_decisions WHERE mediaId IN (:mediaIds) AND isConfirmedDeleted = 0")
    suspend fun deletePendingByMediaIds(mediaIds: List<Long>)

    @Query("DELETE FROM media_decisions WHERE decision = 'DELETE' AND isConfirmedDeleted = 0")
    suspend fun clearPendingDeletions()

    @Query("UPDATE media_decisions SET isConfirmedDeleted = 1 WHERE mediaId IN (:mediaIds)")
    suspend fun markConfirmedDeleted(mediaIds: List<Long>)

    @Query("SELECT COUNT(*) FROM media_decisions WHERE decision = 'DELETE' AND isConfirmedDeleted = 1")
    fun observeConfirmedDeletedCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM media_decisions WHERE decision = 'DELETE' AND isConfirmedDeleted = 1")
    fun observeConfirmedDeletedBytes(): Flow<Long>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM media_decisions WHERE decision = 'DELETE' AND isConfirmedDeleted = 0")
    fun observePendingDeleteBytes(): Flow<Long>

    @Query("SELECT * FROM sorting_sessions ORDER BY updatedAtMs DESC")
    fun observeSessions(): Flow<List<SortingSessionEntity>>

    @Query("SELECT * FROM sorting_sessions WHERE scopeKey = :scopeKey LIMIT 1")
    suspend fun getSession(scopeKey: String): SortingSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: SortingSessionEntity)

    @Query("SELECT COUNT(*) FROM sorting_sessions WHERE isCompleted = 1")
    fun observeCompletedSessionsCount(): Flow<Int>

    @Insert
    suspend fun insertActionLog(log: ActionLogEntity): Long

    @Query("SELECT * FROM action_log WHERE scopeKey = :scopeKey AND isReverted = 0 ORDER BY id DESC LIMIT :limit")
    suspend fun getRecentActionsForScope(scopeKey: String, limit: Int): List<ActionLogEntity>

    @Query("UPDATE action_log SET isReverted = 1 WHERE id = :id")
    suspend fun markActionReverted(id: Long)

    @Query("SELECT COUNT(*) FROM action_log WHERE isReverted = 0 AND isVideo = 0")
    fun observePhotosReviewed(): Flow<Int>

    @Query("SELECT COUNT(*) FROM action_log WHERE isReverted = 0 AND isVideo = 1")
    fun observeVideosReviewed(): Flow<Int>

    @Query("SELECT COUNT(*) FROM action_log WHERE isReverted = 0 AND decision = 'KEEP'")
    fun observeKeptCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM action_log WHERE isReverted = 0 AND decision = 'DELETE'")
    fun observeMarkedDeleteCount(): Flow<Int>

    @Query(
        """
        SELECT yearMonth,
               COUNT(*) AS reviewedCount,
               SUM(CASE WHEN decision = 'KEEP' THEN 1 ELSE 0 END) AS keptCount,
               SUM(CASE WHEN decision = 'DELETE' THEN 1 ELSE 0 END) AS markedDeleteCount,
               SUM(CASE WHEN decision = 'DELETE' THEN sizeBytes ELSE 0 END) AS bytesMarkedDelete
        FROM action_log
        WHERE isReverted = 0
        GROUP BY yearMonth
        ORDER BY yearMonth DESC
        LIMIT 12
        """
    )
    fun observeMonthlySummary(): Flow<List<MonthStatRow>>

    @Query("DELETE FROM media_decisions WHERE isConfirmedDeleted = 0")
    suspend fun clearUnconfirmedDecisions()

    @Query("DELETE FROM sorting_sessions")
    suspend fun clearSessions()

    @Query("DELETE FROM action_log")
    suspend fun clearActionLogs()

    // SAF folders
    @Query("SELECT * FROM saf_folders ORDER BY addedAtMs DESC")
    fun observeSafFolders(): Flow<List<SafFolderEntity>>

    @Query("SELECT * FROM saf_folders ORDER BY addedAtMs DESC")
    suspend fun getSafFoldersOnce(): List<SafFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSafFolder(folder: SafFolderEntity)

    @Query("DELETE FROM saf_folders WHERE treeUri = :treeUri")
    suspend fun deleteSafFolder(treeUri: String)

    // Kept files
    @Query("SELECT fileKey FROM kept_files")
    fun observeKeptFileKeys(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKeptFiles(items: List<KeptFileEntity>)

    @Query("DELETE FROM kept_files WHERE fileKey IN (:keys)")
    suspend fun removeKeptFiles(keys: List<String>)

    // Pending file deletions (queue-first, never immediate permanent delete)
    @Query("SELECT * FROM pending_file_deletions ORDER BY decidedAtMs DESC")
    fun observePendingFileDeletions(): Flow<List<PendingFileDeleteEntity>>

    @Query("SELECT * FROM pending_file_deletions")
    suspend fun getPendingFileDeletionsOnce(): List<PendingFileDeleteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingFileDeletions(items: List<PendingFileDeleteEntity>)

    @Query("DELETE FROM pending_file_deletions WHERE fileKey IN (:keys)")
    suspend fun deletePendingFilesByKeys(keys: List<String>)

    @Query("DELETE FROM pending_file_deletions")
    suspend fun clearPendingFileDeletions()

    // Duplicate hash cache
    @Query("SELECT * FROM media_hash_cache")
    suspend fun getAllCachedHashes(): List<MediaHashCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedHashes(entries: List<MediaHashCacheEntity>)

    @Query("DELETE FROM media_hash_cache")
    suspend fun clearHashCache()

    @Query("SELECT COUNT(*) FROM media_hash_cache")
    fun observeCachedHashCount(): Flow<Int>
}
