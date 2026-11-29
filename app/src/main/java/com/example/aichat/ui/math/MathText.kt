package com.example.aichat.ui.math

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import io.ratex.DisplayList
import io.ratex.RaTeXFontLoader
import io.ratex.RaTeXRenderer

private val DisplayFormulaPadding = 8.dp

/**
 * Text that draws its LaTeX formulas. Inline formulas sit in the text line. Display formulas get a row of their
 * own, centered when they fit and scrolled sideways when they do not. Formulas show up once they are laid out, so
 * a streaming reply shows each one as its closing delimiter arrives. A formula RaTeX cannot draw shows its source.
 */
@Composable
fun MathText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    immediate: Boolean = false,
) {
    val segments = remember(text) { parseMathSegments(text) }
    val argb = color.toArgb()
    val keys = remember(segments, argb) { formulaKeysOf(segments, argb) }
    MathTextContent(
        segments = segments,
        formulas = if (immediate) immediateFormulas(keys) else rememberFormulas(keys),
        style = style,
        color = color,
        modifier = modifier,
    )
}

/**
 * Lays [keys] out on the calling thread, so a screenshot preview captures every formula. The app never uses this:
 * [rememberFormulas] lays out in the background and lets the text show first.
 */
@Composable
private fun immediateFormulas(keys: List<FormulaKey>): Map<FormulaKey, FormulaResult> {
    val context = LocalContext.current
    return remember(keys) {
        RaTeXFontLoader.ensureLoaded(context)
        keys.associateWith { layOutFormula(it) }
    }
}

/** [MathText] with its formulas already laid out. Formulas missing from [formulas] are still pending. */
@Composable
fun MathTextContent(
    segments: List<MathSegment>,
    formulas: Map<FormulaKey, FormulaResult>,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val argb = color.toArgb()
    val blocks = remember(segments) { splitBlocks(segments) }
    Column(modifier = modifier) {
        blocks.forEach { block ->
            when (block) {
                is Block.Paragraph -> InlineParagraph(block.segments, formulas, style, color, argb)
                is Block.Display -> DisplayFormula(block.segment, formulas, style, color, argb)
            }
        }
    }
}

/** Consecutive text and inline formulas form one paragraph. A display formula ends it and gets its own block. */
private sealed interface Block {
    class Paragraph(val segments: List<MathSegment>) : Block

    class Display(val segment: MathSegment.Display) : Block
}

private fun splitBlocks(segments: List<MathSegment>): List<Block> {
    val blocks = mutableListOf<Block>()
    var run = mutableListOf<MathSegment>()
    fun endRun() {
        val paragraph = run.trimmedParagraph()
        if (paragraph.isNotEmpty()) blocks += Block.Paragraph(paragraph)
        run = mutableListOf()
    }
    segments.forEach { segment ->
        if (segment is MathSegment.Display) {
            endRun()
            blocks += Block.Display(segment)
        } else {
            run += segment
        }
    }
    endRun()
    return blocks
}

/**
 * Drops the whitespace at both ends of a paragraph. The newlines that separate it from a display formula would
 * otherwise add empty lines, and a paragraph that is only whitespace disappears.
 */
private fun List<MathSegment>.trimmedParagraph(): List<MathSegment> {
    if (isEmpty()) return this
    val trimmed = toMutableList()
    val first = trimmed.first()
    if (first is MathSegment.Text) trimmed[0] = MathSegment.Text(first.value.trimStart())
    val last = trimmed.last()
    if (last is MathSegment.Text) trimmed[trimmed.lastIndex] = MathSegment.Text(last.value.trimEnd())
    return trimmed.filter { it !is MathSegment.Text || it.value.isNotEmpty() }
}

@Composable
private fun InlineParagraph(
    segments: List<MathSegment>,
    formulas: Map<FormulaKey, FormulaResult>,
    style: TextStyle,
    color: Color,
    argb: Int,
) {
    val density = LocalDensity.current
    val fontSizePx = with(density) { style.fontSize.toPx() }
    val measurer = rememberTextMeasurer()
    val (fontAscentPx, fontDescentPx) = remember(measurer, style) { fontAscentAndDescentPx(measurer, style) }
    val inlineContent = mutableMapOf<String, InlineTextContent>()
    var extraLinePx = 0f
    val text = buildAnnotatedString {
        segments.forEach { segment ->
            when (segment) {
                is MathSegment.Text -> append(segment.value)
                is MathSegment.Display -> Unit
                is MathSegment.Inline -> when (val result = formulas[FormulaKey(segment.latex, false, argb)]) {
                    // Still being laid out: nothing is drawn yet.
                    null -> Unit
                    is FormulaResult.Failed -> append(segment.source)
                    is FormulaResult.Ready -> {
                        val id = "formula${inlineContent.size}"
                        val renderer = rendererFor(result.list, fontSizePx)
                        // The placeholder covers the part above the baseline. The formula's depth hangs below it.
                        inlineContent[id] = InlineTextContent(
                            placeholder = Placeholder(
                                width = with(density) { renderer.widthPx.toDp().toSp() },
                                height = with(density) { renderer.heightPx.toDp().toSp() },
                                placeholderVerticalAlign = PlaceholderVerticalAlign.AboveBaseline,
                            ),
                        ) {
                            FormulaCanvas(renderer, Modifier.size(formulaSize(density, renderer)))
                        }
                        appendInlineContent(id, alternateText = formulaDescription(segment.latex))
                        // A fixed line height ignores what the placeholder adds above or below the text, so the
                        // paragraph's line height is grown instead. Half of the extra goes above and half below.
                        val overhangPx = maxOf(
                            renderer.heightPx - fontAscentPx,
                            renderer.depthPx - fontDescentPx,
                            0f,
                        )
                        extraLinePx = maxOf(extraLinePx, 2f * overhangPx)
                    }
                }
            }
        }
    }
    val paragraphStyle = if (extraLinePx > 0f) {
        val baseLinePx = if (style.lineHeight.isSpecified) {
            with(density) { style.lineHeight.toPx() }
        } else {
            fontAscentPx + fontDescentPx
        }
        style.copy(
            lineHeight = with(density) { (baseLinePx + extraLinePx).toDp().toSp() },
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    } else {
        style
    }
    Text(
        text = text,
        style = paragraphStyle,
        color = color,
        inlineContent = inlineContent,
    )
}

/**
 * The ascent and descent of the text in [style], in pixels, measured from a one-line layout. The ascent is positive
 * and points up from the baseline, and the descent points down.
 */
private fun fontAscentAndDescentPx(measurer: TextMeasurer, style: TextStyle): Pair<Float, Float> {
    val layout = measurer.measure(AnnotatedString("x"), style)
    val baseline = layout.getLineBaseline(0)
    return (baseline - layout.getLineTop(0)) to (layout.getLineBottom(0) - baseline)
}

@Composable
private fun DisplayFormula(
    segment: MathSegment.Display,
    formulas: Map<FormulaKey, FormulaResult>,
    style: TextStyle,
    color: Color,
    argb: Int,
) {
    when (val result = formulas[FormulaKey(segment.latex, true, argb)]) {
        null -> Unit
        is FormulaResult.Failed -> Text(
            text = segment.source,
            style = style,
            color = color,
            modifier = Modifier.padding(vertical = DisplayFormulaPadding),
        )
        is FormulaResult.Ready -> {
            val density = LocalDensity.current
            val renderer = remember(result.list, style.fontSize) {
                rendererFor(result.list, with(density) { style.fontSize.toPx() })
            }
            val size = formulaSize(density, renderer, includeDepth = true)
            val scroll = rememberScrollState()
            val formula = Modifier.size(size).semantics { contentDescription = formulaDescription(segment.latex) }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(vertical = DisplayFormulaPadding)) {
                if (size.width <= maxWidth) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        FormulaCanvas(renderer, formula)
                    }
                } else {
                    Box(modifier = Modifier.horizontalScroll(scroll)) {
                        FormulaCanvas(renderer, formula)
                    }
                }
            }
        }
    }
}

/**
 * The text TalkBack reads for a formula. It is the LaTeX without its `$` or `\(` delimiters. A spoken form of the
 * math would replace this function, and both the inline and display paths would pick it up.
 */
internal fun formulaDescription(latex: String): String = latex

/** Draws [renderer] onto the Compose canvas. The renderer's origin is the top-left corner of [modifier]'s box. */
@Composable
private fun FormulaCanvas(renderer: RaTeXRenderer, modifier: Modifier) {
    Canvas(modifier) {
        drawIntoCanvas { canvas -> renderer.draw(canvas.nativeCanvas) }
    }
}

private fun rendererFor(list: DisplayList, fontSizePx: Float): RaTeXRenderer =
    RaTeXRenderer(list, fontSizePx) { RaTeXFontLoader.getTypeface(it) }

private fun formulaSize(density: Density, renderer: RaTeXRenderer, includeDepth: Boolean = false): DpSize =
    with(density) {
        DpSize(
            width = renderer.widthPx.toDp(),
            height = (if (includeDepth) renderer.totalHeightPx else renderer.heightPx).toDp(),
        )
    }
