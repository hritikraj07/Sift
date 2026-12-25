package com.sift.gallery

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.navigation.SiftNavHost
import com.sift.gallery.permissions.GalleryPermissionHelper
import com.sift.gallery.ui.theme.SiftTheme
import com.sift.gallery.viewmodel.FilesViewModel
import com.sift.gallery.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false

        val app = application as SiftApplication

        setContent {
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current
            val mainViewModel: MainViewModel = viewModel(
                factory = MainViewModel.Factory(app.repository)
            )
            val filesViewModel: FilesViewModel = viewModel(
                factory = FilesViewModel.Factory(app.repository)
            )
            val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()

            val galleryPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                mainViewModel.onPermissionCheckNeeded(fromLauncherResult = true)
            }

            val audioPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                mainViewModel.onAudioPermissionResult()
            }

            val safTreeLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { treeUri ->
                mainViewModel.onSafTreeSelected(treeUri)
            }

            val deleteLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                mainViewModel.onSystemDeleteResult(result.resultCode == Activity.RESULT_OK)
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        mainViewModel.onPermissionCheckNeeded(fromLauncherResult = false)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val resolveShareableUri = remember(context) {
                { item: DeviceFileItem ->
                    val raw = runCatching { item.uri.toUri() }.getOrNull()
                    if (raw != null && raw.scheme == "file" && !raw.path.isNullOrBlank()) {
                        runCatching {
                            androidx.core.content.FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                java.io.File(raw.path!!)
                            )
                        }.getOrNull() ?: raw
                    } else {
                        raw
                    }
                }
            }

            val openDeviceFile = remember(context, filesViewModel, resolveShareableUri) {
                { item: DeviceFileItem ->
                    val targetUri = resolveShareableUri(item)
                    if (targetUri == null) {
                        filesViewModel.postStatus("Could not resolve file location.")
                    } else {
                        val mime = item.mimeType.ifBlank { "*/*" }
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(targetUri, mime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            context.startActivity(Intent.createChooser(viewIntent, "Open ${item.name}"))
                        } catch (_: ActivityNotFoundException) {
                            filesViewModel.postStatus("No app found on this device to open ${item.name}.")
                        } catch (_: SecurityException) {
                            filesViewModel.postStatus("Android denied read access for ${item.name}.")
                        }
                    }
                }
            }

            val shareDeviceFiles = remember(context, filesViewModel, resolveShareableUri) {
                { items: List<DeviceFileItem> ->
                    val uris = ArrayList(items.mapNotNull { resolveShareableUri(it) })
                    if (uris.isEmpty()) {
                        filesViewModel.postStatus("No valid files selected to share.")
                    } else {
                        val intent = if (uris.size == 1) {
                            val single = items.first()
                            Intent(Intent.ACTION_SEND).apply {
                                type = single.mimeType.ifBlank { "*/*" }
                                putExtra(Intent.EXTRA_STREAM, uris.first())
                                clipData = ClipData.newRawUri(single.name, uris.first())
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        } else {
                            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                type = "*/*"
                                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                val clip = ClipData.newRawUri(items.first().name, uris.first())
                                for (i in 1 until uris.size) {
                                    clip.addItem(ClipData.Item(uris[i]))
                                }
                                clipData = clip
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        }
                        try {
                            context.startActivity(Intent.createChooser(intent, "Share files"))
                        } catch (_: ActivityNotFoundException) {
                            filesViewModel.postStatus("No sharing target available on this device.")
                        } catch (_: SecurityException) {
                            filesViewModel.postStatus("Android denied share access for selected file(s).")
                        }
                    }
                }
            }

            SiftTheme(
                themeMode = preferences.themeMode,
                reduceAnimations = preferences.reduceAnimations
            ) {
                SiftNavHost(
                    mainViewModel = mainViewModel,
                    filesViewModel = filesViewModel,
                    onRequestPermission = {
                        galleryPermissionLauncher.launch(GalleryPermissionHelper.permissionsToRequest())
                    },
                    onRequestAudioPermission = {
                        audioPermissionLauncher.launch(GalleryPermissionHelper.audioPermissionToRequest())
                    },
                    onRequestAllFilesAccess = {
                        GalleryPermissionHelper.openAllFilesAccessSettings(this)
                    },
                    onAddSafFolder = {
                        safTreeLauncher.launch(null)
                    },
                    onOpenAppSettings = {
                        GalleryPermissionHelper.openAppSettings(this)
                    },
                    onLaunchIntentSender = { sender ->
                        deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    },
                    onOpenDeviceFile = openDeviceFile,
                    onShareDeviceFiles = shareDeviceFiles
                )
            }
        }
    }
}
