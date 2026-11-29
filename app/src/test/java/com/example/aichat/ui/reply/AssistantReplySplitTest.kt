package com.example.aichat.ui.reply

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantReplySplitTest {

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
}
