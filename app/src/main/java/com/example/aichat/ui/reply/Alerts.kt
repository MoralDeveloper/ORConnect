package com.example.aichat.ui.reply

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import com.example.aichat.R
import com.mikepenz.markdown.compose.components.MarkdownComponent
import com.mikepenz.markdown.compose.elements.MarkdownAlert
import com.mikepenz.markdown.model.MarkdownAlertColors
import com.mikepenz.markdown.model.MarkdownAlertIcons
import com.mikepenz.markdown.model.MarkdownAlertType
import com.mikepenz.markdown.model.markdownAlertColors
import com.mikepenz.markdown.model.markdownAlertIcons
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

/**
 * Draws a GitHub alert (`> [!NOTE]`, `> [!WARNING]`, ...). The title comes from `strings.xml`, so it can be translated.
 */
internal val ReplyAlert: MarkdownComponent = { model ->
    // The parser only emits an alert node for one of the five known markers, so the fallback is never used.
    val type = model.node.alertType(model.content) ?: MarkdownAlertType.NOTE
    MarkdownAlert(
        content = model.content,
        node = model.node,
        type = type,
        title = stringResource(type.titleRes()),
        style = model.typography.alertTitle,
    )
}

/**
 * The marker of an alert node, such as `[!NOTE]`, resolved to its [MarkdownAlertType]. Returns null when the
 * node has no marker that the parser accepts.
 */
internal fun ASTNode.alertType(content: String): MarkdownAlertType? =
    findChildOfType(GFMTokenTypes.ALERT_TITLE)?.let { title ->
        MarkdownAlertType.from(content.substring(title.startOffset, title.endOffset))
    }

@StringRes
internal fun MarkdownAlertType.titleRes(): Int = when (this) {
    MarkdownAlertType.NOTE -> R.string.alert_note
    MarkdownAlertType.TIP -> R.string.alert_tip
    MarkdownAlertType.IMPORTANT -> R.string.alert_important
    MarkdownAlertType.WARNING -> R.string.alert_warning
    MarkdownAlertType.CAUTION -> R.string.alert_caution
}

/**
 * Alert accents from the theme. Material has four accent roles, so [MarkdownAlertType.WARNING] and
 * [MarkdownAlertType.CAUTION] share the error role; their icons differ.
 */
@Composable
internal fun replyAlertColors(): MarkdownAlertColors {
    val scheme = MaterialTheme.colorScheme
    return markdownAlertColors(
        note = scheme.primary,
        tip = scheme.secondary,
        important = scheme.tertiary,
        warning = scheme.error,
        caution = scheme.error,
    )
}

/** Material Symbols Rounded icons for each alert type, tinted by the alert accent when drawn. */
@Composable
internal fun replyAlertIcons(): MarkdownAlertIcons = markdownAlertIcons(
    note = ImageVector.vectorResource(R.drawable.ic_alert_note),
    tip = ImageVector.vectorResource(R.drawable.ic_alert_tip),
    important = ImageVector.vectorResource(R.drawable.ic_alert_important),
    warning = ImageVector.vectorResource(R.drawable.ic_alert_warning),
    caution = ImageVector.vectorResource(R.drawable.ic_alert_caution),
)
