package com.example.aichat.ui.video

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.aichat.R

@Composable
internal fun VideoGenerationProgress(
    state: VideoGenerationRunnerState,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = when {
                state.phase == VideoGenerationPhase.Submitting -> stringResource(R.string.video_submitting)
                state.phase == VideoGenerationPhase.Downloading -> stringResource(R.string.video_downloading)
                state.isActive -> stringResource(R.string.video_status_generating)
                state.hasOwnedOutput -> stringResource(R.string.video_generation_ready)
                else -> stringResource(R.string.video_generation_paused)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.isActive) {
            val progress = state.progress
            if (progress == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        state.statusDetail?.let { detail ->
            Text(
                text = videoStatusDetailText(detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.error?.let { error ->
            Text(
                text = videoGenerationErrorText(error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (state.isActive) {
            TextButton(onClick = onStop) {
                Text(stringResource(R.string.stop))
            }
        } else if (state.resumable || state.error != null || state.hasOwnedOutput) {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.retry_reply))
            }
        }
    }
}
