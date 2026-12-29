package com.example.aichat.ui.reply

import android.content.ClipData
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownDimens
import com.mikepenz.markdown.compose.LocalMarkdownPadding
import com.mikepenz.markdown.compose.components.MarkdownComponent
import com.mikepenz.markdown.compose.elements.MarkdownCodeBackground
import com.mikepenz.markdown.compose.elements.MarkdownCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownCodeFence
import com.mikepenz.markdown.compose.elements.MarkdownHighlightedCode
import com.mikepenz.markdown.compose.elements.material.MarkdownBasicText
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.model.markdownDimens
import com.mikepenz.markdown.model.markdownPadding
import kotlinx.coroutines.launch

/** Fenced code, drawn with a header that names the language and copies the code. */
internal val ReplyCodeFence: MarkdownComponent = {
    MarkdownCodeFence(content = it.content, node = it.node, style = it.typography.code) { code, language, style ->
        CodeWithHeader(code = code, language = language, style = style)
    }
}

/** Indented code, drawn with the same header as fenced code. */
internal val ReplyIndentedCode: MarkdownComponent = {
    MarkdownCodeBlock(content = it.content, node = it.node, style = it.typography.code) { code, language, style ->
        CodeWithHeader(code = code, language = language, style = style)
    }
}

@Composable
internal fun ReplyCodeBlock(
    code: String,
    style: TextStyle,
    color: Color,
    headerLabel: String? = null,
    highlight: Boolean = true,
) {
    CompositionLocalProvider(
        LocalMarkdownColors provides markdownColor(text = color),
        LocalMarkdownDimens provides markdownDimens(),
        LocalMarkdownPadding provides markdownPadding(),
    ) {
        CodeWithHeader(code = code, language = null, style = style, headerLabel = headerLabel, highlight = highlight)
    }
}

@Composable
private fun CodeWithHeader(
    code: String,
    language: String?,
    style: TextStyle,
    headerLabel: String? = null,
    highlight: Boolean = true,
) {
    // Previews and screenshots highlight on the calling thread, so the capture never sees the plain text.
    val inspection = LocalInspectionMode.current
    MarkdownCodeBackground(
        color = LocalMarkdownColors.current.codeBackground,
        shape = RoundedCornerShape(LocalMarkdownDimens.current.codeBackgroundCornerSize),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        language = language,
        code = code,
    ) {
        Column {
            CodeHeader(language = language, code = code, headerLabel = headerLabel)
            // The outer box already draws the background. A second translucent background would stack and look lighter.
            CompositionLocalProvider(
                LocalMarkdownColors provides markdownColor(
                    text = LocalMarkdownColors.current.text,
                    codeBackground = Color.Transparent,
                ),
            ) {
                if (highlight) {
                    MarkdownHighlightedCode(code = code, language = language, style = style, immediate = inspection)
                } else {
                    MarkdownCodeBackground(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(LocalMarkdownDimens.current.codeBackgroundCornerSize),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        language = language,
                        code = code,
                    ) {
                        MarkdownBasicText(
                            text = AnnotatedString(code),
                            style = style,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(LocalMarkdownPadding.current.codeBlock),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeHeader(language: String?, code: String, headerLabel: String?) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = headerLabel ?: language.orEmpty().uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IconButton(onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, code))) } }) {
            Icon(
                painter = painterResource(R.drawable.ic_content_copy),
                contentDescription = stringResource(R.string.copy_code),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
