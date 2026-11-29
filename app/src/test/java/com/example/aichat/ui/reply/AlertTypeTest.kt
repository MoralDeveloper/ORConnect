package com.example.aichat.ui.reply

import com.mikepenz.markdown.model.MarkdownAlertType
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlertTypeTest {

    @Test
    fun readsTheMarkerOfAnAlert() {
        val markdown = "> [!WARNING]\n> Careful."
        assertEquals(MarkdownAlertType.WARNING, alertIn(markdown).alertType(markdown))
    }

    @Test
    fun markerIsCaseInsensitive() {
        val markdown = "> [!note]\n> Lower case."
        assertEquals(MarkdownAlertType.NOTE, alertIn(markdown).alertType(markdown))
    }

    @Test
    fun plainBlockquoteIsNotAnAlert() {
        assertNull(findAlert(parse("> Just a quote.")))
    }

    private fun alertIn(markdown: String): ASTNode =
        requireNotNull(findAlert(parse(markdown))) { "No alert node in: $markdown" }

    private fun parse(markdown: CharSequence): ASTNode =
        MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken.NonCancellable).buildMarkdownTreeFromString(markdown)

    private fun findAlert(node: ASTNode): ASTNode? {
        if (node.type == GFMElementTypes.ALERT) return node
        for (child in node.children) {
            findAlert(child)?.let { return it }
        }
        return null
    }
}
