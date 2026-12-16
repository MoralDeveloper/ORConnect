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

internal const val AudioCardTestTag = "AudioCard"

// The card is as tall as a picked thumbnail, and wide enough for most file names.
private val AudioCardWidth = 220.dp
private val AudioCardHeight = 50.dp

// The audio icon sits at the start of the card, and the file name follows it.
private val AudioCardIconSize = 24.dp
private val AudioCardStartPadding = 12.dp
private val AudioCardIconGap = 8.dp

// The remove button is half the height of the card, as on a thumbnail, and its icon keeps the same ratio to it.
private val AudioCardRemoveButtonSize = 25.dp
private val AudioCardRemoveIconSize = 15.dp
private val AudioCardRemoveEndPadding = 8.dp

/**
 * A sound file shown as a card: an audio icon, then its [name] on one line. The card is drawn on surfaceContainerHigh.
 * A picked file also shows a remove button, which calls [onRemove]. A card sent with a message has none.
 */
@Composable
internal fun AudioCard(name: String, modifier: Modifier = Modifier, onRemove: (() -> Unit)? = null) {
    Surface(
        modifier = modifier.size(AudioCardWidth, AudioCardHeight).testTag(AudioCardTestTag),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = AudioCardStartPadding,
                    end = if (onRemove == null) AudioCardStartPadding else AudioCardRemoveEndPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_audio_file),
                contentDescription = null,
                modifier = Modifier.size(AudioCardIconSize),
            )
            Spacer(Modifier.width(AudioCardIconGap))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onRemove != null) {
                FilledTonalIconButton(onClick = onRemove, modifier = Modifier.size(AudioCardRemoveButtonSize)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.remove_media),
                        modifier = Modifier.size(AudioCardRemoveIconSize),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AudioCardPreview() {
    AIChatTheme {
        AudioCard(name = "interview-final.wav", onRemove = {})
    }
}
