package com.example.aichat.ui.video

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.video.downloadGeneratedVideo
import com.example.aichat.ui.main.LocalChatAttachments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VideoGenerationScreen(
    viewModel: VideoGenerationViewModel,
    chatAttachments: ChatAttachments,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val downloadedMessage = stringResource(R.string.video_downloaded)
    val downloadErrorMessage = stringResource(R.string.video_download_error)
    var pendingDownloadReference by rememberSaveable { mutableStateOf<String?>(null) }
    var permissionDialog by rememberSaveable { mutableStateOf<VideoDownloadPermissionDialog?>(null) }

    fun saveVideo(reference: String) {
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                downloadGeneratedVideo(context, chatAttachments, reference)
            }
            Toast.makeText(
                context,
                if (saved) downloadedMessage else downloadErrorMessage,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val requestPermission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        val reference = pendingDownloadReference
        if (reference != null) {
            if (granted) {
                pendingDownloadReference = null
                saveVideo(reference)
            } else {
                val rationale = activity?.shouldShowRequestPermissionRationale(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) == true
                permissionDialog = if (rationale) {
                    VideoDownloadPermissionDialog.Rationale
                } else {
                    VideoDownloadPermissionDialog.Denied
                }
            }
        }
    }

    fun requestDownloadPermission(reference: String) {
        pendingDownloadReference = reference
        requestPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    fun downloadVideo(reference: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveVideo(reference)
            return
        }
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        when {
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED ->
                saveVideo(reference)
            activity?.shouldShowRequestPermissionRationale(permission) == true -> {
                pendingDownloadReference = reference
                permissionDialog = VideoDownloadPermissionDialog.Rationale
            }
            else -> requestDownloadPermission(reference)
        }
    }

    CompositionLocalProvider(LocalChatAttachments provides chatAttachments) {
        VideoGenerationContent(
            uiState = uiState,
            onPromptChange = viewModel::onPromptChange,
            onModelSelect = viewModel::onModelSelect,
            onParameterChange = viewModel::onParameterChange,
            onGenerate = viewModel::onGenerate,
            onStop = viewModel::onStop,
            onRetryCatalog = viewModel::onRetryCatalog,
            onNavigateUp = onNavigateUp,
            onDownload = ::downloadVideo,
            modifier = modifier,
        )
        permissionDialog?.let { dialog ->
            VideoDownloadPermissionDialogContent(
                dialog = dialog,
                onDismissRequest = {
                    permissionDialog = null
                    pendingDownloadReference = null
                },
                onContinue = {
                    val reference = pendingDownloadReference
                    permissionDialog = null
                    if (reference != null) requestDownloadPermission(reference)
                },
                onOpenSettings = {
                    permissionDialog = null
                    pendingDownloadReference = null
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    try {
                        activity?.startActivity(intent)
                            ?: context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, downloadErrorMessage, Toast.LENGTH_SHORT).show()
                    } catch (_: SecurityException) {
                        Toast.makeText(context, downloadErrorMessage, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
}

private enum class VideoDownloadPermissionDialog {
    Rationale,
    Denied,
}

@Composable
private fun VideoDownloadPermissionDialogContent(
    dialog: VideoDownloadPermissionDialog,
    onDismissRequest: () -> Unit,
    onContinue: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val denied = dialog == VideoDownloadPermissionDialog.Denied
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.download_video)) },
        text = {
            Text(
                stringResource(
                    if (denied) {
                        R.string.video_download_permission_denied
                    } else {
                        R.string.video_download_permission_rationale
                    },
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = if (denied) onOpenSettings else onContinue) {
                Text(stringResource(if (denied) R.string.settings else R.string.continue_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
