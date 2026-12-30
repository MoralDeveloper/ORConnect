package com.example.aichat.ui.reply

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.aichat.data.chat.ChatTitleInfo
import com.example.aichat.data.chat.ServerItemInfo
import com.example.aichat.ui.math.MathSegment
import com.example.aichat.ui.math.MathText
import com.example.aichat.ui.math.formulaKeysOf
import com.example.aichat.ui.math.parseMathSegments
import com.example.aichat.ui.math.prewarmFormulas
import com.mikepenz.markdown.compose.LocalMarkdownAlertIcons
import com.mikepenz.markdown.compose.components.MarkdownComponent
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownTable
import com.mikepenz.markdown.compose.elements.MarkdownTableHeader
import com.mikepenz.markdown.compose.elements.MarkdownTableRow
import com.mikepenz.markdown.compose.extendedspans.ExtendedSpans
import com.mikepenz.markdown.compose.extendedspans.RoundedCornerSpanPainter
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.elements.MarkdownCheckBox
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.State
import com.mikepenz.markdown.model.markdownExtendedSpans
import com.mikepenz.markdown.model.parseMarkdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor

private val ReplyTable: MarkdownComponent = { model ->
    MarkdownTable(
        content = model.content,
        node = model.node,
        style = model.typography.table,
        headerBlock = { content, header, tableWidth, style ->
            MarkdownTableHeader(
                content = content,
                header = header,
                tableWidth = tableWidth,
                style = style,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
            )
        },
        rowBlock = { content, row, tableWidth, style ->
            MarkdownTableRow(
                content = content,
                header = row,
                tableWidth = tableWidth,
                style = style,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
            )
        },
    )
}

private val ReplyComponents: MarkdownComponents = markdownComponents(
    checkbox = { MarkdownCheckBox(it.content, it.node, it.typography.text) },
    alert = ReplyAlert,
    codeBlock = ReplyIndentedCode,
    codeFence = ReplyCodeFence,
    table = ReplyTable,
)

/** Gives inline code the rounded background of GitHub's code spans. */
private val ReplyInlineCodeSpans: @Composable () -> ExtendedSpans = {
    remember {
        ExtendedSpans(
            RoundedCornerSpanPainter(
                cornerRadius = 6.sp,
                padding = RoundedCornerSpanPainter.TextPaddingValues(horizontal = 4.sp, vertical = 2.sp),
            ),
        )
    }
}

private const val MaxCachedMarkdownStates = 256
private val ReplyMarkdownFlavour = GFMFlavourDescriptor()
private val MarkdownStateCache = LruCache<String, State>(MaxCachedMarkdownStates)

/**
 * An assistant reply. A block that contains math is drawn by [MathText], which draws its formulas. Every other block
 * is drawn as Markdown, and its code is highlighted. Blocks are separated by blank lines, and a fenced code block
 * is always one block, so the "$" signs in code are never read as math.
 *
 * Markdown blocks are parsed immediately when entering composition if not already cached so list items always measure at
 * their real height, and cached across scroll disposal. Updates while streaming parse in the background while keeping
 * the previous parsed state visible.
 */
@Composable
fun AssistantReply(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(text) { groupReply(splitReply(text)) }
    val inspection = LocalInspectionMode.current
    val colors = markdownColor(text = color, alert = replyAlertColors())
    val extendedSpans = markdownExtendedSpans(extendedSpans = ReplyInlineCodeSpans)
    CompositionLocalProvider(LocalMarkdownAlertIcons provides replyAlertIcons()) {
        Column(modifier = modifier) {
            blocks.forEach { block ->
                val chart = block.chart
                val search = block.search
                val fetch = block.fetch
                val shell = block.shell
                val image = block.image
                val reasoning = block.reasoning
                if (chart != null) {
                    ReplyChart(chart)
                } else if (search != null) {
                    ReplyWebSearch(search, style = style)
                } else if (fetch != null) {
                    ReplyWebFetch(fetch)
                } else if (shell != null) {
                    ReplyShell(shell, style = style)
                } else if (block.dateTime) {
                    ReplyDateTime()
                } else if (image != null) {
                    ReplyImage(image, immediate = inspection)
                } else if (reasoning != null) {
                    ReplyReasoning(reasoning, style = style)
                } else if (block.hasMath) {
                    MathText(text = block.text, style = style, color = color, immediate = inspection)
                } else {
                    val state = rememberReplyMarkdownState(block.text, immediate = inspection)
                    Markdown(
                        state = state,
                        colors = colors,
                        typography = markdownTypography(text = style, paragraph = style),
                        modifier = Modifier.fillMaxWidth(),
                        extendedSpans = extendedSpans,
                        components = ReplyComponents,
                    )
                }
            }
        }
    }
}

/**
 * The parsed state of the Markdown in [text], from the cache or parsed now. It is safe to call off
 * the main thread.
 */
internal fun cachedMarkdownState(text: String): State =
    MarkdownStateCache[text] ?: parseMarkdown(text, flavour = ReplyMarkdownFlavour)
        .also { MarkdownStateCache.put(text, it) }

/**
 * Fills the caches for the blocks of [text] on a background thread, so the reply is a cache hit
 * when it enters composition instead of being parsed on the main thread. It splits and groups the
 * reply and derives the formula keys the same way [AssistantReply] and [MathText] do, so the
 * entries it writes are the ones composition reads. [argb] is the color the reply's text is drawn
 * in. Blocks that are not cached, such as charts, are skipped.
 */
internal suspend fun prewarmReply(text: String, context: Context, argb: Int) {
    withContext(Dispatchers.Default) {
        for (block in groupReply(splitReply(text))) {
            val image = block.image
            when {
                block.chart != null || block.search != null || block.shell != null ||
                    block.dateTime || block.reasoning != null -> Unit
                image != null -> prewarmGeneratedImage(image)
                block.hasMath ->
                    prewarmFormulas(context, formulaKeysOf(parseMathSegments(block.text), argb))
                else -> cachedMarkdownState(block.text)
            }
        }
    }
}

@Composable
private fun rememberReplyMarkdownState(text: String, immediate: Boolean): State {
    val holder = remember {
        ReplyMarkdownHolder(state = cachedMarkdownState(text), parsedText = text)
    }
    if (holder.parsedText != text) {
        val cached = MarkdownStateCache[text]
        if (cached != null) {
            holder.state = cached
            holder.parsedText = text
        } else if (immediate) {
            val parsed = parseMarkdown(text, flavour = ReplyMarkdownFlavour)
            MarkdownStateCache.put(text, parsed)
            holder.state = parsed
            holder.parsedText = text
        }
    }
    val currentText by rememberUpdatedState(text)
    if (!immediate) {
        LaunchedEffect(holder) {
            snapshotFlow { currentText }
                .conflate()
                .collect { next ->
                    if (holder.parsedText == next) return@collect
                    val parsed = MarkdownStateCache[next]
                        ?: withContext(Dispatchers.Default) {
                            parseMarkdown(next, flavour = ReplyMarkdownFlavour)
                        }.also { MarkdownStateCache.put(next, it) }
                    holder.state = parsed
                    holder.parsedText = next
                }
        }
    }
    return holder.state
}

private class ReplyMarkdownHolder(state: State, var parsedText: String) {
    var state by mutableStateOf(state)
}

/**
 * A run of lines of a reply. [hasMath] is true when the run contains formulas that [MathText] must draw. [chart] is set
 * when the run is a `chart` block whose JSON is valid, [search] when it is a `web-search` block whose JSON is valid,
 * [fetch] when it is a `web-fetch` block whose JSON is valid, [shell] when it is a `shell-command` block whose JSON is
 * valid, [dateTime] when it is a `datetime-status` block, [image] when it is a `generated-image` block whose JSON is
 * valid, and [reasoning] when it is a `reasoning` block whose JSON holds a text. [text] is the reasoning in that case.
 * An invalid block stays an ordinary code block.
 */
internal data class ReplyBlock(
    val text: String,
    val hasMath: Boolean,
    val chart: ChartSpec? = null,
    val search: WebSearchStatus? = null,
    val shell: ShellCall? = null,
    val dateTime: Boolean = false,
    val image: GeneratedImage? = null,
    val fetch: WebFetchStatus? = null,
    val reasoning: String? = null,
)

/**
 * Joins adjacent blocks without math into one block, so the text between two formulas is one Markdown document.
 * Each Markdown document is laid out on its own, so drawing a run of text as several of them shows only the first.
 * A chart, a web search or fetch status, a shell command, a date and time status, an image or reasoning is never joined,
 * because it is drawn on its own.
 */
internal fun groupReply(blocks: List<ReplyBlock>): List<ReplyBlock> {
    val groups = mutableListOf<ReplyBlock>()
    for (block in blocks) {
        val last = groups.lastOrNull()
        if (last != null && !last.hasMath && !block.hasMath && last.isText() && block.isText()) {
            groups[groups.lastIndex] = ReplyBlock("${last.text}\n\n${block.text}", hasMath = false)
        } else {
            groups += block
        }
    }
    return groups
}

private fun ReplyBlock.isText(): Boolean =
    chart == null && search == null && fetch == null && shell == null && !dateTime && image == null && reasoning == null

internal fun replyOutputText(text: String): String =
    splitReply(text)
        .filter { it.isText() }
        .joinToString(separator = "\n\n") { it.text }

/** An opening or closing code fence: three or more backticks or tildes, indented by at most three spaces. */
private val FenceLine = Regex("""^ {0,3}(`{3,}|~{3,})(.*)$""")

/** The info string of a fence that starts a chart block. */
private const val ChartInfo = "chart"

/**
 * Splits [text] into blocks. Blank lines end a block, except inside a fenced code block, which is always one block
 * and never contains math. A fence that is never closed runs to the end of the reply.
 */
internal fun splitReply(text: String): List<ReplyBlock> {
    val blocks = mutableListOf<ReplyBlock>()
    val lines = mutableListOf<String>()
    var openFence: String? = null
    var openInfo = ""
    fun endBlock(code: Boolean, info: String = "", closed: Boolean = true) {
        // A chat title block and a server item are kept in the text for the model, and the reply does not show them.
        if (code && (info == ChatTitleInfo || info == ServerItemInfo)) {
            lines.clear()
            return
        }
        // A reasoning block is drawn as a card. Its JSON is the line after the opening fence, and the closing fence is
        // the last line when the block is closed. A block still open at the end of the text is drawn as it stands.
        if (code && info == ReasoningInfo) {
            val json = lines.drop(1).let { if (closed) it.dropLast(1) else it }.joinToString("\n")
            val reasoning = parseReasoningText(json)
            if (reasoning != null) {
                blocks += ReplyBlock(reasoning, hasMath = false, reasoning = reasoning)
                lines.clear()
                return
            }
        }
        if (lines.any { it.isNotBlank() }) {
            val raw = lines.joinToString("\n")
            // The app does not render HTML, and the Markdown renderer drops HTML it does not know, so tags are shown as text.
            val body = if (code) raw else escapeHtmlTags(raw)
            val hasMath = !code && parseMathSegments(body).any { it !is MathSegment.Text }
            // The JSON is the lines between the opening and closing fence.
            val json = lines.drop(1).dropLast(1).joinToString("\n")
            val chart = if (info == ChartInfo) parseChartSpec(json) else null
            val search = if (info == WebSearchInfo) parseWebSearchStatus(json) else null
            val fetch = if (info == WebFetchInfo) parseWebFetchStatus(json) else null
            val shell = if (info == ShellCommandInfo) parseShellCall(json) else null
            val dateTime = info == DateTimeStatusInfo
            val image = if (info == GeneratedImageInfo) parseGeneratedImage(json) else null
            blocks += ReplyBlock(body, hasMath, chart, search, shell, dateTime, image, fetch)
        }
        lines.clear()
    }
    text.lines().forEach { line ->
        val fence = FenceLine.matchEntire(line)
        val open = openFence
        when {
            open != null -> {
                lines += line
                // A closing fence uses the same character, is at least as long as the opening one, and has no info string.
                if (fence != null && fence.groupValues[2].isBlank() && closes(fence.groupValues[1], open)) {
                    openFence = null
                    endBlock(code = true, info = openInfo)
                }
            }
            fence != null -> {
                endBlock(code = false)
                openFence = fence.groupValues[1]
                openInfo = fence.groupValues[2].trim()
                lines += line
            }
            line.isBlank() -> endBlock(code = false)
            else -> lines += line
        }
    }
    // A reasoning block still open at the end of the text is drawn as it stands, so its card shows while it streams.
    val unclosedInfo = if (openFence != null && openInfo == ReasoningInfo) ReasoningInfo else ""
    endBlock(code = openFence != null, info = unclosedInfo, closed = false)
    return blocks
}

private fun closes(closing: String, opening: String): Boolean =
    closing.first() == opening.first() && closing.length >= opening.length

/**
 * A code span, which is kept, or an HTML tag such as `<div>`, `</p>` or `<details open>`, which is escaped. A tag
 * already preceded by a backslash is left alone. Autolinks such as `<https://example.com>` do not match.
 */
private val CodeSpanOrHtmlTag = Regex("""(`+)[\s\S]*?\1|(?<!\\)</?[A-Za-z][A-Za-z0-9-]*(?:\s[^<>]*)?/?>""")

/** A `<` that starts a tag name. Inside a code span it is followed by a zero-width space so the tag is not lexed. */
private val TagStartInCode = Regex("<(?=/?[A-Za-z])")

/**
 * Escapes the HTML tags in [text] with a backslash, so the Markdown renderer shows them as text. Without the escape it
 * drops them, and the reply shows nothing where the tag was. The renderer also drops HTML inside a code span, so the
 * `<` of a tag in a code span is followed by a zero-width space, which keeps the glyphs and leaves the code visible.
 */
internal fun escapeHtmlTags(text: String): String =
    CodeSpanOrHtmlTag.replace(text) { match ->
        when {
            match.value.startsWith("`") -> match.value.replace(TagStartInCode, "<\u200B")
            match.value.startsWith("<") -> "\\" + match.value
            else -> match.value
        }
    }
