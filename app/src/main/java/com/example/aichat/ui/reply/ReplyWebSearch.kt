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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.main.labelRes

/**
 * A web search in a reply. It starts collapsed, and tapping its status line expands it to show the search as JSON.
 * The state is kept while the reply stays in composition.
 */
@Composable
internal fun ReplyWebSearch(status: WebSearchStatus, style: TextStyle, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    WebSearchCard(
        status = status,
        style = style,
        expanded = expanded,
        onToggle = { expanded = !expanded },
        modifier = modifier,
    )
}

/**
 * The status line of a web search, drawn on the background of the reply rather than on a card of its own: a globe,
 * "Searched for" and the query, then the number of results and a chevron. The query is cut to one line when it is long.
 * The chevron points right when the card is collapsed and down when it is [expanded]. Expanded, the search is drawn
 * below the status line as JSON in a code block, the same as other code in a reply. Tapping the status line calls
 * [onToggle].
 */
@Composable
internal fun WebSearchCard(
    status: WebSearchStatus,
    style: TextStyle,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
    )
    val toggleLabel = stringResource(if (expanded) R.string.web_search_collapse else R.string.web_search_expand)
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = toggleLabel, onClick = onToggle)
                .padding(vertical = 4.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_language),
                contentDescription = null,
                tint = muted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.web_search_searched_for),
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = status.query,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = pluralStringResource(R.plurals.web_search_results, status.results, status.results),
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
                maxLines = 1,
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = muted,
                modifier = Modifier.size(20.dp).rotate(chevronRotation),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                status.engine?.let { engine ->
                    Text(
                        text = stringResource(R.string.web_search_engine_used, stringResource(engine.labelRes())),
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                AssistantReply(
                    text = "```json\n${status.actionJson()}\n```",
                    style = style,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
        }
    }
}
