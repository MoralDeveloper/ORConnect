package com.example.aichat.ui.math

/**
 * A piece of an assistant reply. Math is LaTeX between `$...$` or `\(...\)` (inline), or between `$$...$$` or
 * `\[...\]` (display). [source] is the text the formula came from. It is shown as-is when RaTeX cannot draw the
 * formula.
 */
sealed interface MathSegment {
    /** Plain text. Escaped dollar signs (`\$`) are already turned into `$`. */
    data class Text(val value: String) : MathSegment

    data class Inline(val latex: String, val source: String) : MathSegment

    data class Display(val latex: String, val source: String) : MathSegment
}

/**
 * Splits [text] into plain text and math.
 *
 * A single `$` starts inline math only when the next character is not whitespace. It ends only at a `$` that follows
 * a non-space character and is not followed by a digit, so prices such as "$5 and $10" stay plain text. Inline math
 * stays on one line. A delimiter with no closing partner is plain text. A reply that is still streaming therefore
 * shows the formula once its closing delimiter arrives.
 */
fun parseMathSegments(text: String): List<MathSegment> {
    val segments = mutableListOf<MathSegment>()
    val plain = StringBuilder()
    var index = 0
    while (index < text.length) {
        val match = mathAt(text, index)
        when {
            match != null -> {
                flushPlainText(plain, segments)
                segments += match.segment
                index = match.end
            }
            // An unmatched "$$" is literal. Skipping both characters keeps the second "$" from opening inline math.
            text.startsWith("$$", index) -> {
                plain.append("$$")
                index += 2
            }
            text.startsWith("\\$", index) -> {
                plain.append('$')
                index += 2
            }
            else -> {
                plain.append(text[index])
                index++
            }
        }
    }
    flushPlainText(plain, segments)
    return segments
}

private class MathMatch(val segment: MathSegment, val end: Int)

private fun flushPlainText(plain: StringBuilder, segments: MutableList<MathSegment>) {
    if (plain.isEmpty()) return
    segments += MathSegment.Text(plain.toString())
    plain.clear()
}

private fun mathAt(text: String, start: Int): MathMatch? = when {
    text.startsWith("$$", start) -> displayDollars(text, start)
    text[start] == '$' -> inlineDollar(text, start)
    text.startsWith("\\[", start) -> delimited(text, start, open = "\\[", close = "\\]", display = true)
    text.startsWith("\\(", start) -> delimited(text, start, open = "\\(", close = "\\)", display = false)
    else -> null
}

private fun displayDollars(text: String, start: Int): MathMatch? {
    val contentStart = start + 2
    var index = contentStart
    while (index < text.length) {
        when {
            text.startsWith("$$", index) ->
                return mathMatch(text, start, contentStart, index, index + 2, display = true)
            text[index] == '\\' -> index += 2
            else -> index++
        }
    }
    return null
}

private fun inlineDollar(text: String, start: Int): MathMatch? {
    val contentStart = start + 1
    if (contentStart >= text.length || text[contentStart].isWhitespace()) return null
    var index = contentStart
    while (index < text.length) {
        when (text[index]) {
            '\\' -> index += 2
            '\n' -> return null
            // An unescaped "$" that cannot close the formula means this "$" was a price, not math.
            '$' -> return if (closesInlineDollar(text, index)) {
                mathMatch(text, start, contentStart, index, index + 1, display = false)
            } else {
                null
            }
            else -> index++
        }
    }
    return null
}

private fun closesInlineDollar(text: String, index: Int): Boolean {
    val afterIsDigit = index + 1 < text.length && text[index + 1].isDigit()
    return !text[index - 1].isWhitespace() && !afterIsDigit
}

private fun delimited(text: String, start: Int, open: String, close: String, display: Boolean): MathMatch? {
    val contentStart = start + open.length
    var index = contentStart
    while (index < text.length) {
        when {
            // The closing delimiter is checked before escapes, so "\)" closes the formula instead of being skipped.
            text.startsWith(close, index) ->
                return mathMatch(text, start, contentStart, index, index + close.length, display)
            !display && text[index] == '\n' -> return null
            text[index] == '\\' -> index += 2
            else -> index++
        }
    }
    return null
}

/** Trims the formula's LaTeX. Empty formulas are not math, so they stay plain text. */
private fun mathMatch(
    text: String,
    start: Int,
    contentStart: Int,
    contentEnd: Int,
    end: Int,
    display: Boolean,
): MathMatch? {
    val latex = text.substring(contentStart, contentEnd).trim()
    if (latex.isEmpty()) return null
    val source = text.substring(start, end)
    val segment = if (display) {
        MathSegment.Display(latex, source)
    } else {
        MathSegment.Inline(latex, source)
    }
    return MathMatch(segment, end)
}
