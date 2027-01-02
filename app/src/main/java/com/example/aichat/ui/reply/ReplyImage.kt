package com.example.aichat.ui.reply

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
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.aichat.R
import com.example.aichat.ui.components.ImageViewer
import com.example.aichat.ui.components.decodeDownsampledImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MaxCachedImageKilobytes = 16 * 1024

private val ImageBitmapCache = object : LruCache<String, ImageBitmap>(MaxCachedImageKilobytes) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
        ((value.width.toLong() * value.height * 4) / 1024).toInt().coerceAtLeast(1)
}

internal enum class DownloadPermissionDialog {
    Rationale,
    Denied,
}

/**
 * An image the model generated, drawn at the width of the reply and at its own proportions. The image is decoded in the
 * background, so the reply does not stall. While it decodes, a tile of the height it will have is drawn, when the block
 * records its size. With [immediate], it is decoded on the calling thread, for previews and screenshots, which capture
 * the finished image. Decoded bitmaps are cached so scrolling keeps their height. Nothing is drawn when the image
 * cannot be decoded and its size is not known.
 */
@Composable
internal fun ReplyImage(image: GeneratedImage, modifier: Modifier = Modifier, immediate: Boolean = false) {
    val cached = ImageBitmapCache[image.url]
    val bitmap: ImageBitmap? = when {
        cached != null -> cached
        immediate -> remember(image.url) {
            decodeGeneratedImage(image)?.also { ImageBitmapCache.put(image.url, it) }
        }
        else -> produceState<ImageBitmap?>(initialValue = null, image.url) {
            val decoded = withContext(Dispatchers.Default) { decodeGeneratedImage(image) }
            if (decoded != null) ImageBitmapCache.put(image.url, decoded)
            value = decoded
        }.value
    }
    val imageId = remember(image.url) { image.cacheId }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val imageLabel = stringResource(R.string.generated_image_description)
    val copiedMessage = stringResource(R.string.image_copied)
    val copyErrorMessage = stringResource(R.string.image_copy_error)
    val downloadedMessage = stringResource(R.string.image_downloaded)
    val downloadErrorMessage = stringResource(R.string.image_download_error)
    val shareTitle = stringResource(R.string.share_image)
    val shareErrorMessage = stringResource(R.string.image_share_error)
    var viewing by rememberSaveable(image.url) { mutableStateOf(false) }
    var menuExpanded by rememberSaveable(image.url) { mutableStateOf(false) }
    var pendingPermissionImageId by rememberSaveable { mutableStateOf<String?>(null) }
    var permissionDialog by rememberSaveable(image.url) { mutableStateOf<DownloadPermissionDialog?>(null) }

    fun saveImage() {
        scope.launch {
            val saved = withContext(Dispatchers.IO) { downloadGeneratedImage(context, image) }
            val message = if (saved) downloadedMessage else downloadErrorMessage
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val requestPermission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        val requestedImageId = pendingPermissionImageId
        pendingPermissionImageId = null
        if (requestedImageId == imageId) {
            if (granted) {
                saveImage()
            } else {
                val rationale = activity?.shouldShowRequestPermissionRationale(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) == true
                permissionDialog = if (rationale) {
                    DownloadPermissionDialog.Rationale
                } else {
                    DownloadPermissionDialog.Denied
                }
            }
        }
    }

    fun requestDownloadPermission() {
        pendingPermissionImageId = imageId
        requestPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    fun copyImage() {
        scope.launch {
            val clip = withContext(Dispatchers.IO) { generatedImageClipData(context, image, imageLabel) }
            if (clip != null) {
                clipboard.setClipEntry(ClipEntry(clip))
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
                    Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, copyErrorMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun shareImage() {
        scope.launch {
            val shareIntent = withContext(Dispatchers.IO) {
                generatedImageShareIntent(context, image, imageLabel)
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

    fun downloadImage() {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> saveImage()
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED -> saveImage()
            activity?.shouldShowRequestPermissionRationale(permission) == true -> {
                permissionDialog = DownloadPermissionDialog.Rationale
            }
            else -> requestDownloadPermission()
        }
    }

    ReplyImageContent(
        bitmap = bitmap,
        ratio = image.aspectRatio,
        menuExpanded = menuExpanded,
        onMenuExpandedChange = { menuExpanded = it },
        onImageClick = { viewing = true },
        onCopy = { copyImage() },
        onShare = { shareImage() },
        onDownload = { downloadImage() },
        modifier = modifier,
    )
    if (viewing && bitmap != null) {
        ImageViewer(bitmap, imageLabel, onDismissRequest = { viewing = false })
    }
    permissionDialog?.let { dialog ->
        DownloadPermissionDialogContent(
            dialog = dialog,
            onDismissRequest = { permissionDialog = null },
            onContinue = {
                permissionDialog = null
                requestDownloadPermission()
            },
            onOpenSettings = {
                permissionDialog = null
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                activity?.startActivity(intent)
                    ?: context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
        )
    }
}

@Composable
internal fun DownloadPermissionDialogContent(
    dialog: DownloadPermissionDialog,
    onDismissRequest: () -> Unit = {},
    onContinue: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val denied = dialog == DownloadPermissionDialog.Denied
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.download_image)) },
        text = {
            Text(
                stringResource(
                    if (denied) R.string.download_permission_denied else R.string.download_permission_rationale,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = if (denied) onOpenSettings else onContinue) {
                Text(stringResource(if (denied) R.string.settings else R.string.continue_action))
            }
        },
        dismissButton = {
            TextButton(onClick = if (denied) onContinue else onDismissRequest) {
                Text(stringResource(if (denied) R.string.continue_action else R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReplyImageContent(
    bitmap: ImageBitmap?,
    ratio: Float?,
    menuExpanded: Boolean = false,
    onMenuExpandedChange: (Boolean) -> Unit = {},
    onImageClick: () -> Unit = {},
    onCopy: () -> Unit = {},
    onShare: () -> Unit = {},
    onDownload: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    Box(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.generated_image_description),
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .clickable(onClickLabel = stringResource(R.string.view_image), onClick = onImageClick),
            )
            Box(modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                FilledTonalIconButton(onClick = { onMenuExpandedChange(true) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_horiz),
                        contentDescription = stringResource(R.string.image_options),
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
                                text = { Text(stringResource(R.string.copy_message)) },
                                onClick = {
                                    onMenuExpandedChange(false)
                                    onCopy()
                                },
                                leadingIcon = {
                                    Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null)
                                },
                                shape = MenuDefaults.itemShape(0, 3).shape,
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.download_image)) },
                                onClick = {
                                    onMenuExpandedChange(false)
                                    onDownload()
                                },
                                leadingIcon = {
                                    Icon(painterResource(R.drawable.ic_download), contentDescription = null)
                                },
                                shape = MenuDefaults.itemShape(1, 3).shape,
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share_image)) },
                                onClick = {
                                    onMenuExpandedChange(false)
                                    onShare()
                                },
                                leadingIcon = {
                                    Icon(painterResource(R.drawable.ic_share), contentDescription = null)
                                },
                                shape = MenuDefaults.itemShape(2, 3).shape,
                            )
                        }
                    }
                }
            }
        } else if (ratio != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
        }
    }
}

/**
 * Decodes [image] into the cache, so its first frame is an immediate cache hit, and returns the decoded picture. Call
 * it off the main thread. An image that cannot be decoded is not cached, and it returns null.
 */
internal fun prewarmGeneratedImage(image: GeneratedImage): ImageBitmap? {
    ImageBitmapCache[image.url]?.let { return it }
    val decoded = decodeGeneratedImage(image) ?: return null
    ImageBitmapCache.put(image.url, decoded)
    return decoded
}


/** The decoded [image] if it is cached, or null. */
internal fun cachedGeneratedImage(image: GeneratedImage): ImageBitmap? = ImageBitmapCache[image.url]

/**
 * Decodes the base64 payload of [image], downsampled to at most [MaxDecodedImageSide] on its longer side. Returns null
 * when the payload is not an image the platform can read.
 */
private fun decodeGeneratedImage(image: GeneratedImage): ImageBitmap? {
    val bytes = image.bytes() ?: return null
    return decodeDownsampledImage(bytes)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
