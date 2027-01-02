package com.example.aichat.ui.main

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.video.downloadGeneratedVideo
import com.example.aichat.data.video.generatedVideoShareIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun GeneratedVideo(
    reference: String,
    modifier: Modifier = Modifier,
    chatAttachments: ChatAttachments? = LocalChatAttachments.current,
) {
    val context = LocalContext.current
    var menuExpanded by rememberSaveable(reference) { mutableStateOf(false) }
    if (chatAttachments == null) {
        GeneratedVideoContent(
            reference = reference,
            onDownload = {},
            onShare = {},
            menuExpanded = menuExpanded,
            onMenuExpandedChange = { menuExpanded = it },
            modifier = modifier,
        )
        return
    }
    val activity = remember(context) { context.findVideoActivity() }
    val scope = rememberCoroutineScope()
    val downloadedMessage = stringResource(R.string.video_downloaded)
    val downloadErrorMessage = stringResource(R.string.video_download_error)
    val shareTitle = stringResource(R.string.share_video)
    val shareErrorMessage = stringResource(R.string.video_share_error)
    val videoLabel = stringResource(R.string.generated_video_description)
    var pendingDownloadReference by rememberSaveable { mutableStateOf<String?>(null) }
    var permissionDialog by rememberSaveable { mutableStateOf<VideoDownloadPermissionDialog?>(null) }

    fun saveVideo(videoReference: String) {
        scope.launch {
            val saved = try {
                withContext(Dispatchers.IO) {
                    downloadGeneratedVideo(context, chatAttachments, videoReference)
                }
            } catch (_: SecurityException) {
                false
            }
            Toast.makeText(
                context,
                if (saved) downloadedMessage else downloadErrorMessage,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val requestPermission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        val pendingReference = pendingDownloadReference
        if (pendingReference != null) {
            if (granted) {
                pendingDownloadReference = null
                saveVideo(pendingReference)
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

    fun requestDownloadPermission(videoReference: String) {
        pendingDownloadReference = videoReference
        requestPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    fun downloadVideo() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveVideo(reference)
            return
        }
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        when {
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED -> saveVideo(reference)
            activity?.shouldShowRequestPermissionRationale(permission) == true -> {
                pendingDownloadReference = reference
                permissionDialog = VideoDownloadPermissionDialog.Rationale
            }
            else -> requestDownloadPermission(reference)
        }
    }

    fun shareVideo() {
        scope.launch {
            val shareIntent = withContext(Dispatchers.IO) {
                generatedVideoShareIntent(context, chatAttachments, reference, videoLabel)
            }
            if (shareIntent == null) {
                Toast.makeText(context, shareErrorMessage, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val chooser = Intent.createChooser(shareIntent, shareTitle)
            val started = try {
                activity?.startActivity(chooser)
                    ?: context.startActivity(chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
            if (!started) Toast.makeText(context, shareErrorMessage, Toast.LENGTH_SHORT).show()
        }
    }

    CompositionLocalProvider(LocalChatAttachments provides chatAttachments) {
        GeneratedVideoContent(
            reference = reference,
            onDownload = { downloadVideo() },
            onShare = { shareVideo() },
            menuExpanded = menuExpanded,
            onMenuExpandedChange = { menuExpanded = it },
            modifier = modifier,
        )
    }
    permissionDialog?.let { dialog ->
        VideoDownloadPermissionDialogContent(
            dialog = dialog,
            onDismissRequest = {
                permissionDialog = null
                pendingDownloadReference = null
            },
            onContinue = {
                val pendingReference = pendingDownloadReference
                permissionDialog = null
                if (pendingReference != null) requestDownloadPermission(pendingReference)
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GeneratedVideoContent(
    reference: String,
    onDownload: (String) -> Unit,
    onShare: (String) -> Unit = {},
    menuExpanded: Boolean = false,
    onMenuExpandedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        SentVideo(
            reference = reference,
            preview = null,
            size = null,
            modifier = Modifier.fillMaxWidth(),
            contentDescription = stringResource(R.string.generated_video_description),
            fillAvailableWidth = true,
        )
        Box(modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            FilledTonalIconButton(onClick = { onMenuExpandedChange(true) }) {
                Icon(
                    painter = painterResource(R.drawable.ic_more_horiz),
                    contentDescription = stringResource(R.string.video_options),
                )
            }
            DropdownMenuPopup(
                expanded = menuExpanded,
                onDismissRequest = { onMenuExpandedChange(false) },
            ) {
                DisableSelection {
                    DropdownMenuGroup(
                        shapes = MenuDefaults.groupShape(0, 1),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 4.dp),
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.download_video)) },
                            onClick = {
                                onMenuExpandedChange(false)
                                onDownload(reference)
                            },
                            leadingIcon = {
                                Icon(painterResource(R.drawable.ic_download), contentDescription = null)
                            },
                            shape = MenuDefaults.itemShape(0, 2).shape,
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.share_video)) },
                            onClick = {
                                onMenuExpandedChange(false)
                                onShare(reference)
                            },
                            leadingIcon = {
                                Icon(painterResource(R.drawable.ic_share), contentDescription = null)
                            },
                            shape = MenuDefaults.itemShape(1, 2).shape,
                        )
                    }
                }
            }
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

private tailrec fun Context.findVideoActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findVideoActivity()
    else -> null
}
