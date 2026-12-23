package com.example.aichat.ui.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReasoningBlockTest {

    @Test
    fun aFragmentReadsBackAsItWasWrittenInTheBlock() {
        val fragment = "He said \"hi\"\\ and\nleft\tok, é 😀"
        val json = "{\"text\":\"${jsonStringContent(fragment)}\"}"

        assertEquals(fragment, parseReasoningText(json))
    }

    @Test
    fun aStreamedBlockWithoutItsClosingQuoteAndBraceGivesItsTextSoFar() {
        assertEquals("Thin", parseReasoningText("{\"text\":\"Thin"))
        assertEquals("", parseReasoningText("{\"text\":\""))
    }

    @Test
    fun jsonThatIsNotATextIsNotReasoning() {
        assertNull(parseReasoningText("{\"other\":\"x\"}"))
        assertNull(parseReasoningText("not json"))
    }

    @Test
    fun aReasoningBlockIsItsOwnBlockAndIsNotJoinedToTheText() {
        val block = "```reasoning\n{\"text\":\"Think.\"}\n```"

        assertEquals(
            listOf(
                ReplyBlock("Before.", hasMath = false),
                ReplyBlock("Think.", hasMath = false, reasoning = "Think."),
                ReplyBlock("After.", hasMath = false),
            ),
            groupReply(splitReply("Before.\n\n$block\n\nAfter.")),
        )
    }

    @Test
    fun anOpenReasoningBlockIsDrawnAsItStandsWhileItStreams() {
        assertEquals(
            listOf(ReplyBlock("Thin", hasMath = false, reasoning = "Thin")),
            splitReply("```reasoning\n{\"text\":\"Thin"),
        )
    }

    @Test
    fun anInvalidReasoningBlockStaysACodeBlock() {
        val fence = "```reasoning\nnot json\n```"

        assertEquals(listOf(ReplyBlock(fence, hasMath = false)), splitReply(fence))
    }
}
