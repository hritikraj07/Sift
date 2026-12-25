package com.sift.gallery.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "media_decisions",
    indices = [
        Index(value = ["decision", "isConfirmedDeleted"]),
        Index(value = ["scopeKey"])
    ]
)
data class MediaDecisionEntity(
    @PrimaryKey val mediaId: Long,
    val decision: String,
    val scopeKey: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val contentUri: String,
    val displayName: String,
    val durationMs: Long,
    val bucketName: String,
    val decidedAtMs: Long,
    val isConfirmedDeleted: Boolean = false
)

@Entity(tableName = "sorting_sessions")
data class SortingSessionEntity(
    @PrimaryKey val scopeKey: String,
    val scopeLabel: String,
    val bucketId: Long?,
    val lastMediaId: Long?,
    val currentIndex: Int,
    val reviewedCount: Int,
    val totalCount: Int,
    val updatedAtMs: Long,
    val isCompleted: Boolean
)

@Entity(
    tableName = "action_log",
    indices = [Index(value = ["dayEpoch"]), Index(value = ["scopeKey", "isReverted"])]
)
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: Long,
    val scopeKey: String,
    val previousDecision: String?,
    val decision: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val contentUri: String,
    val displayName: String,
    val durationMs: Long,
    val bucketName: String,
    val timestampMs: Long,
    val dayEpoch: Long,
    val yearMonth: String,
    val isReverted: Boolean = false
)

@Entity(tableName = "saf_folders")
data class SafFolderEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val addedAtMs: Long
)

@Entity(tableName = "kept_files")
data class KeptFileEntity(
    @PrimaryKey val fileKey: String,
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val keptAtMs: Long
)

@Entity(tableName = "pending_file_deletions")
data class PendingFileDeleteEntity(
    @PrimaryKey val fileKey: String,
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long,
    val folderName: String,
    val source: String,
    val mediaStoreId: Long?,
    val treeUri: String?,
    val decidedAtMs: Long
)

@Entity(tableName = "media_hash_cache")
data class MediaHashCacheEntity(
    @PrimaryKey val mediaId: Long,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val sha256: String?,
    val pHash: Long?,
    val dHash: Long?,
    val meanColorRgb: Int?,
    val updatedAtMs: Long
)
