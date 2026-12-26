package com.example.aichat.ui.reply

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.example.aichat.R

/**
 * The reasoning of the model as a card. It starts collapsed, and the arrow in its header expands and collapses it. The
 * state is kept while the reply stays in composition.
 */
@Composable
internal fun ReplyReasoning(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ReasoningCard(
        text = text,
        style = style,
        expanded = expanded,
        onToggle = { expanded = !expanded },
        modifier = modifier,
    )
}

/**
 * The reasoning on a card drawn on surfaceContainerHigh. The header has a brain icon, the "Reasoning" title and an arrow,
 * which points down when the card is collapsed and up when it is [expanded]. The reasoning follows the header as Markdown
 * in the muted color, and is left out while the card is collapsed. Tapping the header calls [onToggle].
 */
@Composable
internal fun ReasoningCard(
    text: String,
    style: TextStyle,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
    )
    val toggleLabel = stringResource(if (expanded) R.string.reasoning_collapse else R.string.reasoning_expand)
    Surface(
        modifier = modifier.padding(vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = toggleLabel, onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_psychology),
                    contentDescription = null,
                    tint = muted,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.reasoning_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = muted,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painter = painterResource(R.drawable.ic_expand_more),
                    contentDescription = null,
                    tint = muted,
                    modifier = Modifier.size(24.dp).rotate(arrowRotation),
                )
            }
            AnimatedVisibility(visible = expanded) {
                AssistantReply(
                    text = text,
                    style = style,
                    color = muted,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
            }
        }
    }
}
