package com.sift.gallery.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.sift.gallery.domain.model.PermissionAccessState

object GalleryPermissionHelper {

    fun permissionsToRequest(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun audioPermissionToRequest(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasAllFilesAccess(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
        else -> isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun openAllFilesAccessSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.fromParts("package", context.packageName, null)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(appIntent) }
                .onFailure { runCatching { context.startActivity(fallbackIntent) } }
        } else {
            openAppSettings(context)
        }
    }

    fun checkAccessState(context: Context, requestedOnce: Boolean): PermissionAccessState {
        val fullGranted = hasFullAccess(context)
        if (fullGranted) return PermissionAccessState.FULL

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val selectedGranted = isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            if (selectedGranted) return PermissionAccessState.PARTIAL
        }

        return if (requestedOnce) PermissionAccessState.DENIED else PermissionAccessState.NOT_REQUESTED
    }

    fun checkAudioAccessState(context: Context, requestedOnce: Boolean): PermissionAccessState {
        if (hasAudioAccess(context)) return PermissionAccessState.FULL
        return if (requestedOnce) PermissionAccessState.DENIED else PermissionAccessState.NOT_REQUESTED
    }

    fun hasAnyMediaAccess(context: Context): Boolean {
        if (hasFullAccess(context)) return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    }

    fun hasFullAccess(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            isGranted(context, Manifest.permission.READ_MEDIA_IMAGES) &&
                isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
        else -> isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasImageAccess(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            isGranted(context, Manifest.permission.READ_MEDIA_IMAGES) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
        else -> isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasVideoAccess(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            isGranted(context, Manifest.permission.READ_MEDIA_VIDEO) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
        else -> isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasAudioAccess(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            isGranted(context, Manifest.permission.READ_MEDIA_AUDIO)
        else -> isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }
}
