package com.example.aichat.ui.main

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.reply.replyOutputText
import kotlinx.coroutines.launch

@Composable
internal fun AssistantReplyActions(
    text: String,
    onRetryReply: () -> Unit,
    onDeleteReply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val iconTint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (text.isNotBlank()) {
            IconButton(
                onClick = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, replyOutputText(text))))
                    }
                },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_content_copy),
                    contentDescription = stringResource(R.string.copy_reply),
                    tint = iconTint,
                )
            }
        }
        IconButton(onClick = onRetryReply) {
            Icon(
                painter = painterResource(R.drawable.ic_cached),
                contentDescription = stringResource(R.string.retry_reply),
                tint = iconTint,
            )
        }
        IconButton(onClick = onDeleteReply) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = stringResource(R.string.delete_reply),
                tint = iconTint,
            )
        }
    }
}
