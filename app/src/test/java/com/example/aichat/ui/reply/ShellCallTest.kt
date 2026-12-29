package com.example.aichat.ui.reply

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShellCallTest {

    @Test
    fun commandsAreJoinedOnOneLineInTheOrderTheyRan() {
        assertEquals(
            "which git curl wget; echo '---'; timeout 60 git clone --depth 1 https://a.example/r",
            ShellCall(listOf("which git curl wget", "echo '---'", "timeout 60 git clone --depth 1 https://a.example/r"))
                .commandLine(),
        )
    }

    @Test
    fun aMultiLineCommandIsOneLineWithItsWhitespaceCollapsed() {
        assertEquals(
            "cat <<EOF > a.txt echo done",
            ShellCall(listOf("  cat <<EOF >  a.txt\n\n  echo done  ")).commandLine(),
        )
    }

    @Test
    fun aBlockWithCommandsIsParsed() {
        assertEquals(ShellCall(listOf("ls")), parseShellCall("""{"commands":["ls"]}"""))
    }

    @Test
    fun aBlockWithoutCommandsOrInvalidJsonIsNotParsed() {
        assertNull(parseShellCall("""{"commands":[]}"""))
        assertNull(parseShellCall("""{"query":"ls"}"""))
        assertNull(parseShellCall("not json"))
    }

    @Test
    fun outputsStayAlignedWithCommandsAndPreserveBothStreams() {
        val item = Json.parseToJsonElement(
            """{"output":[{"stdout":"first\n","stderr":""},{"stdout":"","stderr":"second error\n"},""" +
                """{"stdout":"partial","stderr":"problem"}]}""",
        )

        val outputs = ShellCall(listOf("one", "two", "three"), item).outputsByCommand()

        assertEquals(
            listOf(
                ShellCommandOutput("first\n", ""),
                ShellCommandOutput("", "second error\n"),
                ShellCommandOutput("partial", "problem"),
            ),
            outputs,
        )
        assertEquals("first\n", outputs[0].displayText())
        assertEquals("second error\n", outputs[1].displayText())
        assertEquals("partial\nproblem", outputs[2].displayText())
    }

    @Test
    fun missingAndMalformedOutputIsEmptyWithoutShiftingLaterResults() {
        val item = Json.parseToJsonElement(
            """{"output":[null,{"stdout":7,"stderr":"kept"},{"stdout":"last","stderr":false},""" +
                """{"stdout":"extra"}]}""",
        )

        assertEquals(
            listOf(
                ShellCommandOutput("", ""),
                ShellCommandOutput("", "kept"),
                ShellCommandOutput("last", ""),
            ),
            ShellCall(listOf("one", "two", "three"), item).outputsByCommand(),
        )
        assertEquals(
            listOf(ShellCommandOutput("", ""), ShellCommandOutput("", "")),
            ShellCall(listOf("one", "two")).outputsByCommand(),
        )
        assertEquals(
            listOf(ShellCommandOutput("", "")),
            ShellCall(listOf("one"), Json.parseToJsonElement("""{"output":{}}""")).outputsByCommand(),
        )
    }
}
