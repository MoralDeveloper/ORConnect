package com.example.aichat.ui.reply

import com.example.aichat.data.settings.WebFetchEngine
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantReplySplitTest {

    @Test
    fun aChatTitleBlockIsNotShownInTheReply() {
        val block = "```chat-title\n{\"id\":\"call_1\",\"arguments\":\"{}\",\"output\":\"ok\"}\n```"

        assertEquals(
            listOf(ReplyBlock("Hi.", hasMath = false), ReplyBlock("About.", hasMath = false)),
            splitReply("Hi.\n\n$block\n\nAbout."),
        )
    }

    @Test
    fun aServerItemBlockIsNotShownInTheReply() {
        val block = "```server-item\n{\"id\":\"ws_1\",\"type\":\"openrouter:web_search\"}\n```"

        assertEquals(
            listOf(ReplyBlock("Hi.", hasMath = false), ReplyBlock("About.", hasMath = false)),
            splitReply("Hi.\n\n$block\n\nAbout."),
        )
    }

    @Test
    fun emptyReplyHasNoBlocks() {
        assertEquals(emptyList<ReplyBlock>(), splitReply(""))
    }

    @Test
    fun blankLinesSeparateBlocks() {
        assertEquals(
            listOf(ReplyBlock("First.\nStill first.", hasMath = false), ReplyBlock("Second.", hasMath = false)),
            splitReply("First.\nStill first.\n\nSecond."),
        )
    }

    @Test
    fun aBlockWithFormulaIsMarkedAsMath() {
        assertEquals(
            listOf(ReplyBlock("Solve \$x\$.", hasMath = true), ReplyBlock("Done.", hasMath = false)),
            splitReply("Solve \$x\$.\n\nDone."),
        )
    }

    @Test
    fun aFencedCodeBlockIsOneBlockAndItsDollarSignsAreNotMath() {
        assertEquals(
            listOf(
                ReplyBlock("Run:", hasMath = false),
                ReplyBlock("```sh\necho \$HOME\n\n\$x\$\n```", hasMath = false),
                ReplyBlock("Done.", hasMath = false),
            ),
            splitReply("Run:\n```sh\necho \$HOME\n\n\$x\$\n```\nDone."),
        )
    }

    @Test
    fun aFenceClosesOnlyWithTheSameMarkerAndAtLeastTheSameLength() {
        assertEquals(
            listOf(
                ReplyBlock("````\n```\n~~~\n````", hasMath = false),
                ReplyBlock("After \$x\$", hasMath = true),
            ),
            splitReply("````\n```\n~~~\n````\n\nAfter \$x\$"),
        )
    }

    @Test
    fun anUnclosedFenceRunsToTheEndAsCode() {
        assertEquals(listOf(ReplyBlock("```\n\$x\$", hasMath = false)), splitReply("```\n\$x\$"))
    }

    @Test
    fun adjacentTextBlocksAreJoinedIntoOneMarkdownDocument() {
        assertEquals(
            listOf(ReplyBlock("# Title\n\nA paragraph.\n\n- item", hasMath = false)),
            groupReply(splitReply("# Title\n\nA paragraph.\n\n- item")),
        )
    }

    @Test
    fun textAroundAFormulaStaysInSeparateGroups() {
        assertEquals(
            listOf(
                ReplyBlock("Before.\n\nTwo.", hasMath = false),
                ReplyBlock("Solve \$x\$.", hasMath = true),
                ReplyBlock("After.\n\nThree.", hasMath = false),
            ),
            groupReply(splitReply("Before.\n\nTwo.\n\nSolve \$x\$.\n\nAfter.\n\nThree.")),
        )
    }

    @Test
    fun aValidChartBlockIsItsOwnBlockAndIsNotJoinedToTheText() {
        val chart = ChartSpec(ChartType.COLUMN, null, listOf("Jan", "Feb"), listOf(ChartSeries(values = listOf(4f, 7f))))
        val fence = "```chart\n{\"type\": \"column\", \"labels\": [\"Jan\", \"Feb\"], \"series\": [{\"values\": [4, 7]}]}\n```"
        val blocks = splitReply("Sales:\n$fence\nDone.")
        assertEquals(
            listOf(
                ReplyBlock("Sales:", hasMath = false),
                ReplyBlock(fence, hasMath = false, chart = chart),
                ReplyBlock("Done.", hasMath = false),
            ),
            groupReply(blocks),
        )
    }

    @Test
    fun aValidPieChartBlockIsItsOwnBlockAndIsNotJoinedToTheText() {
        val chart = ChartSpec(ChartType.PIE, null, listOf("Cats", "Dogs"), listOf(ChartSeries(values = listOf(2f, 3f))))
        val fence = "```chart\n{\"type\": \"pie\", \"labels\": [\"Cats\", \"Dogs\"], \"series\": [{\"values\": [2, 3]}]}\n```"
        assertEquals(
            listOf(
                ReplyBlock("Pets:", hasMath = false),
                ReplyBlock(fence, hasMath = false, chart = chart),
                ReplyBlock("Done.", hasMath = false),
            ),
            groupReply(splitReply("Pets:\n$fence\nDone.")),
        )
    }

    @Test
    fun anInvalidChartBlockStaysACodeBlock() {
        val fence = "```chart\n{\"type\": \"pie\", \"labels\": [], \"series\": []}\n```"
        assertEquals(listOf(ReplyBlock(fence, hasMath = false)), splitReply(fence))
    }

    @Test
    fun anUnclosedChartBlockIsCodeUntilItsFenceArrives() {
        assertEquals(
            listOf(ReplyBlock("```chart\n{\"type\": \"line\"", hasMath = false)),
            splitReply("```chart\n{\"type\": \"line\""),
        )
    }

    @Test
    fun aValidWebSearchBlockIsItsOwnBlockAndIsNotJoinedToTheText() {
        val status = WebSearchStatus("latest Android news", 1, listOf("https://a.example/news"))
        val fence = "```web-search\n" +
            "{\"query\":\"latest Android news\",\"results\":1,\"sources\":[\"https://a.example/news\"]}\n```"
        assertEquals(
            listOf(
                ReplyBlock("Searching:", hasMath = false),
                ReplyBlock(fence, hasMath = false, search = status),
                ReplyBlock("Done.", hasMath = false),
            ),
            groupReply(splitReply("Searching:\n$fence\nDone.")),
        )
    }

    @Test
    fun aWebSearchBlockWrittenBeforeSourcesExistedIsStillAValidBlock() {
        val status = WebSearchStatus("latest Android news", 5)
        val fence = "```web-search\n{\"query\":\"latest Android news\",\"results\":5}\n```"
        assertEquals(listOf(ReplyBlock(fence, hasMath = false, search = status)), splitReply(fence))
    }

    @Test
    fun anInvalidWebSearchBlockStaysACodeBlock() {
        val fence = "```web-search\n{\"query\":\"news\",\"results\":0}\n```"
        assertEquals(listOf(ReplyBlock(fence, hasMath = false)), splitReply(fence))
    }

    @Test
    fun aValidWebFetchBlockIsItsOwnBlockAndIsNotJoinedToTheText() {
        val status = WebFetchStatus("https://a.example/page")
        val fence = "```web-fetch\n{\"url\":\"https://a.example/page\"}\n```"
        assertEquals(
            listOf(
                ReplyBlock("Reading:", hasMath = false),
                ReplyBlock(fence, hasMath = false, fetch = status),
                ReplyBlock("Done.", hasMath = false),
            ),
            groupReply(splitReply("Reading:\n$fence\nDone.")),
        )
    }

    @Test
    fun aWebFetchBlockReadsItsEngine() {
        val status = WebFetchStatus("https://a.example/page", engine = WebFetchEngine.Firecrawl)
        val fence = "```web-fetch\n{\"url\":\"https://a.example/page\",\"engine\":\"Firecrawl\"}\n```"

        assertEquals(listOf(ReplyBlock(fence, hasMath = false, fetch = status)), splitReply(fence))
    }

    @Test
    fun anInvalidWebFetchBlockStaysACodeBlock() {
        val fence = "```web-fetch\n{\"url\":\" \"}\n```"
        assertEquals(listOf(ReplyBlock(fence, hasMath = false)), splitReply(fence))
    }

    @Test
    fun aValidShellCommandBlockIsItsOwnBlockAndIsNotJoinedToTheText() {
        val call = ShellCall(listOf("ls -la"))
        val fence = "```shell-command\n{\"commands\":[\"ls -la\"]}\n```"
        assertEquals(
            listOf(
                ReplyBlock("Listing:", hasMath = false),
                ReplyBlock(fence, hasMath = false, shell = call),
                ReplyBlock("Done.", hasMath = false),
            ),
            groupReply(splitReply("Listing:\n$fence\nDone.")),
        )
    }

    @Test
    fun anInvalidShellCommandBlockStaysACodeBlock() {
        val fence = "```shell-command\n{\"commands\":[]}\n```"
        assertEquals(listOf(ReplyBlock(fence, hasMath = false)), splitReply(fence))
    }

    @Test
    fun aGeneratedImageBlockIsItsOwnBlockAndIsNotJoinedToTheText() {
        val image = GeneratedImage("data:image/png;base64,QUJD")
        val fence = "```generated-image\n{\"url\":\"data:image/png;base64,QUJD\"}\n```"
        assertEquals(
            listOf(
                ReplyBlock("Here:", hasMath = false),
                ReplyBlock(fence, hasMath = false, image = image),
                ReplyBlock("Done.", hasMath = false),
            ),
            groupReply(splitReply("Here:\n$fence\nDone.")),
        )
    }

    @Test
    fun anInvalidGeneratedImageBlockStaysACodeBlock() {
        val fence = "```generated-image\n{\"url\":\"https://a.example/cat.png\"}\n```"
        assertEquals(listOf(ReplyBlock(fence, hasMath = false)), splitReply(fence))
    }

    @Test
    fun aDateTimeStatusBlockIsItsOwnBlockAndIsNotJoinedToTheText() {
        val fence = "```datetime-status\n```"
        assertEquals(
            listOf(
                ReplyBlock("Checking:", hasMath = false),
                ReplyBlock(fence, hasMath = false, dateTime = true),
                ReplyBlock("Done.", hasMath = false),
            ),
            groupReply(splitReply("Checking:\n$fence\nDone.")),
        )
    }

    @Test
    fun outputTextKeepsOrdinaryCodeBlocks() {
        val code = "```kotlin\nval answer = 42\n```"

        assertEquals("Before.\n\n$code\n\nAfter.", replyOutputText("Before.\n\n$code\n\nAfter."))
    }

    @Test
    fun htmlTagsInTextAreEscapedSoTheyAreShown() {
        assertEquals(
            listOf(ReplyBlock("\\<div>Hello\\</div>", hasMath = false)),
            splitReply("<div>Hello</div>"),
        )
    }

    @Test
    fun aTagInsideCodeIsNotEscapedButItsLessThanIsFollowedByAZeroWidthSpace() {
        assertEquals(
            listOf(ReplyBlock("Use `<\u200Bdiv>` here.", hasMath = false)),
            splitReply("Use `<div>` here."),
        )
        val fence = "```html\n<div>\n```"
        assertEquals(listOf(ReplyBlock(fence, hasMath = false)), splitReply(fence))
    }

    @Test
    fun aTagInsideCodeParsesAsTextNotAsHtml() {
        val parser = MarkdownParser(GFMFlavourDescriptor())
        val escaped = parser.buildMarkdownTreeFromString(escapeHtmlTags("Use `<div>` here."))
        assertTrue(escaped.allNodes().none { it.type == MarkdownTokenTypes.HTML_TAG })
    }

    @Test
    fun anAutolinkAndAnAlreadyEscapedTagAreNotChanged() {
        assertEquals(
            listOf(ReplyBlock("See <https://example.com> and \\<b>.", hasMath = false)),
            splitReply("See <https://example.com> and \\<b>."),
        )
    }

    @Test
    fun anEscapedTagParsesAsTextAndNotAsHtml() {
        val parser = MarkdownParser(GFMFlavourDescriptor())
        val raw = parser.buildMarkdownTreeFromString("<div>Hello</div>")
        val escaped = parser.buildMarkdownTreeFromString(escapeHtmlTags("<div>Hello</div>"))
        assertTrue(raw.allNodes().any { it.type == MarkdownElementTypes.HTML_BLOCK })
        assertTrue(escaped.allNodes().none { it.type == MarkdownElementTypes.HTML_BLOCK })
        assertTrue(escaped.allNodes().none { it.type == MarkdownTokenTypes.HTML_TAG })
    }

    private fun ASTNode.allNodes(): Sequence<ASTNode> = sequence {
        yield(this@allNodes)
        children.forEach { yieldAll(it.allNodes()) }
    }
}
