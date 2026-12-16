package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme

internal const val FileCardTestTag = "FileCard"

// The card is as tall as a picked thumbnail, and wide enough for most file names.
private val FileCardWidth = 220.dp
private val FileCardHeight = 50.dp

// The icon sits at the start of the card, and the file name follows it.
private val FileCardIconSize = 24.dp
private val FileCardStartPadding = 12.dp
private val FileCardIconGap = 8.dp

// The remove button is half the height of the card, as on a thumbnail, and its icon keeps the same ratio to it.
private val FileCardRemoveButtonSize = 25.dp
private val FileCardRemoveIconSize = 15.dp
private val FileCardRemoveEndPadding = 8.dp

/**
 * A sound file or a document shown as a card: an icon, then its [name] on one line. An audio file has an audio icon, and
 * a document a file icon. A file without a [name] is labelled by its kind. The card is drawn on surfaceContainerHigh.
 * A picked file also shows a remove button, which calls [onRemove]. A file sent with a message has none.
 */
@Composable
internal fun FileCard(
    name: String?,
    isAudio: Boolean,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.size(FileCardWidth, FileCardHeight).testTag(FileCardTestTag),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = FileCardStartPadding,
                    end = if (onRemove == null) FileCardStartPadding else FileCardRemoveEndPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(if (isAudio) R.drawable.ic_audio_file else R.drawable.ic_description),
                contentDescription = null,
                modifier = Modifier.size(FileCardIconSize),
            )
            Spacer(Modifier.width(FileCardIconGap))
            Text(
                text = name ?: stringResource(if (isAudio) R.string.audio_file else R.string.file),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onRemove != null) {
                FilledTonalIconButton(onClick = onRemove, modifier = Modifier.size(FileCardRemoveButtonSize)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.remove_media),
                        modifier = Modifier.size(FileCardRemoveIconSize),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FileCardPreview() {
    AIChatTheme {
        FileCard(name = "interview-final.wav", isAudio = true, onRemove = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun DocumentCardPreview() {
    AIChatTheme {
        FileCard(name = "quarterly-report.pdf", isAudio = false, onRemove = {})
    }
}
