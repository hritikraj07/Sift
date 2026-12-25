package com.sift.gallery.media

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.net.toUri
import com.sift.gallery.domain.model.PendingDeleteItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface DeleteRequestPlan {
    data class SystemAuthorization(
        val intentSender: IntentSender,
        val mediaIds: List<Long>,
        val isTrash: Boolean
    ) : DeleteRequestPlan

    data class CompletedDirectly(val removedIds: Set<Long>) : DeleteRequestPlan
    data class Failed(val message: String) : DeleteRequestPlan
}

class MediaDeleteController(private val context: Context) {

    val supportsTrash: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    suspend fun createDeletePlan(
        items: List<PendingDeleteItem>,
        preferTrash: Boolean
    ): DeleteRequestPlan {
        if (items.isEmpty()) return DeleteRequestPlan.Failed("No items selected.")
        val pairs = items.mapNotNull { item ->
            runCatching { item.mediaId to item.contentUri.toUri() }.getOrNull()
        }
        return createDeletePlanForPairs(pairs, preferTrash)
    }

    suspend fun createDeletePlanForPairs(
        idUriPairs: List<Pair<Long, Uri>>,
        preferTrash: Boolean
    ): DeleteRequestPlan = withContext(Dispatchers.IO) {
        if (idUriPairs.isEmpty()) {
            return@withContext DeleteRequestPlan.Failed("No items selected.")
        }
        val ids = idUriPairs.map { it.first }
        val uris = idUriPairs.map { it.second }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return@withContext runCatching {
                val pendingIntent = if (preferTrash) {
                    MediaStore.createTrashRequest(context.contentResolver, uris, true)
                } else {
                    MediaStore.createDeleteRequest(context.contentResolver, uris)
                }
                DeleteRequestPlan.SystemAuthorization(
                    intentSender = pendingIntent.intentSender,
                    mediaIds = ids,
                    isTrash = preferTrash
                )
            }.getOrElse { error ->
                DeleteRequestPlan.Failed(
                    error.localizedMessage ?: "Android could not prepare the media removal request."
                )
            }
        }

        // Android 10 (API 29) deletes item-by-item and surfaces RecoverableSecurityException.
        val removed = mutableSetOf<Long>()
        for ((mediaId, uri) in idUriPairs) {
            try {
                val count = context.contentResolver.delete(uri, null, null)
                if (count > 0) removed.add(mediaId)
            } catch (recoverable: RecoverableSecurityException) {
                return@withContext DeleteRequestPlan.SystemAuthorization(
                    intentSender = recoverable.userAction.actionIntent.intentSender,
                    mediaIds = listOf(mediaId),
                    isTrash = false
                )
            } catch (error: Exception) {
                return@withContext DeleteRequestPlan.Failed(
                    error.localizedMessage ?: "Could not delete selected file."
                )
            }
        }
        if (removed.isNotEmpty()) {
            DeleteRequestPlan.CompletedDirectly(removed)
        } else {
            DeleteRequestPlan.Failed("No selected files could be removed.")
        }
    }
}
