package com.example.aichat.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.material3.buttons.PlayPauseButton
import androidx.media3.ui.compose.material3.indicator.DurationText
import androidx.media3.ui.compose.material3.indicator.PositionText
import androidx.media3.ui.compose.material3.indicator.ProgressSlider
import androidx.media3.ui.compose.text.ErrorText
import com.example.aichat.R

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun BoxScope.VideoViewerControls(
    player: Player?,
    showControls: Boolean,
) {
    val topControlsFocus = remember { FocusRequester() }
    val centerControlsFocus = remember { FocusRequester() }
    val bottomControlsFocus = remember { FocusRequester() }
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .focusRequester(topControlsFocus)
            .focusProperties { next = centerControlsFocus }
            .focusGroup(),
    )
    Box(
        modifier = Modifier
            .align(Alignment.Center)
            .offset(y = (-96).dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        ErrorText(player) {
            if (error != null) {
                Text(
                    text = stringResource(R.string.video_playback_error),
                    modifier = Modifier
                        .padding(horizontal = 32.dp)
                        .background(
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.shapes.medium,
                        )
                        .padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    Box(
        modifier = Modifier
            .align(Alignment.Center)
            .focusRequester(centerControlsFocus)
            .focusProperties {
                previous = topControlsFocus
                next = bottomControlsFocus
            }
            .focusGroup(),
    ) {
        val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(effectsSpec),
            exit = fadeOut(effectsSpec),
        ) {
            PlayPauseButton(
                player = player,
                modifier = Modifier.size(64.dp),
                painter = {
                    painterResource(if (showPlay) R.drawable.ic_play_arrow else R.drawable.ic_pause)
                },
                iconSize = 32.dp,
                contentDescription = {
                    stringResource(if (showPlay) R.string.play_video else R.string.pause_video)
                },
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .focusRequester(bottomControlsFocus)
            .focusProperties { previous = centerControlsFocus }
            .focusGroup(),
    ) {
        val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(effectsSpec),
            exit = fadeOut(effectsSpec),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PositionText(
                    player = player,
                    modifier = Modifier.padding(end = 8.dp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Box(modifier = Modifier.weight(1f)) {
                    ProgressSlider(player)
                }
                DurationText(
                    player = player,
                    modifier = Modifier.padding(start = 8.dp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
