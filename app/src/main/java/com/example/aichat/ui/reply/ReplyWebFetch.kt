package com.example.aichat.ui.reply

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.main.labelRes

/**
 * The status line of a web fetch in a reply: a link, "Fetched" and the URL. The URL is cut to one line when it is long.
 * Unlike a web search, it has no chevron, as there is no list of results to open.
 */
@Composable
internal fun ReplyWebFetch(status: WebFetchStatus, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .padding(vertical = 4.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_link),
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.web_fetch_fetched),
            style = MaterialTheme.typography.bodyLarge,
            color = muted,
            maxLines = 1,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = status.url,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        status.engine?.let { engine ->
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(engine.labelRes()),
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
                maxLines = 1,
            )
        }
    }
}
